package rich.util.render;

import org.junit.Test;
import java.nio.*;
import static org.junit.Assert.*;

public class GlassTilesTest {
    private final GlassTiles tiles = new GlassTiles();
    private final GlassTiles.Tile[] result = new GlassTiles.Tile[GlassTiles.MAX];
    private final ByteBuffer input = ByteBuffer.allocateDirect(GlassTiles.MAX*40).order(ByteOrder.nativeOrder());

    private GlassTiles.Shape column(int i) {
        return new GlassTiles.Shape(106.5f,279,6,1,1,(i-3)*.286f,-.027f);
    }

    @Test public void screenshotIsPackedAtNativeSize() {
        for(int i=0;i<7;i++) tiles.add(column(i));
        assertEquals(831978,tiles.desired);
        assertEquals(831978,tiles.pack(result,input,GlassTiles.CAP));
        assertEquals(280,input.remaining());
        for(int i=0;i<7;i++) {
            assertEquals(213*558*i,input.getInt(i*40));
            assertEquals(213,input.getInt(i*40+4));
            assertEquals(558,input.getInt(i*40+8));
            assertEquals(column(i).cx(),input.getFloat(i*40+32),.0001);
        }
    }

    @Test public void reducedResolutionAlwaysFits() {
        for(int i=0;i<7;i++) tiles.add(column(i));
        for(int budget=4096;budget<1000000;budget+=1737) {
            int pixels=tiles.pack(result,input,budget);
            assertTrue(pixels>0 && pixels<=budget);
            assertEquals(pixels,result[6].offset()+result[6].columns()*result[6].rows());
        }
    }

    @Test public void motionAndOrderingCannotAliasAnotherTile() {
        tiles.add(column(1)); tiles.add(column(5));
        tiles.pack(result,input,GlassTiles.CAP);
        assertSame(result[1],GlassTiles.find(result,2,0,column(5)));
        assertNull(GlassTiles.find(result,2,0,column(3)));
        assertNull(GlassTiles.find(result,2,0,new GlassTiles.Shape(40,40,6,1,1,0,0)));
        assertNull(GlassTiles.find(result,2,0,new GlassTiles.Shape(106.5f,279,6,1,0,column(1).cx(),-.027f)));
    }

    @Test public void asyncSnapshotIsStableAndReusesTiles() {
        tiles.add(100,50,5,1,1,0,0);
        GlassTiles posted = new GlassTiles();
        posted.snapshot(tiles);
        tiles.clear();
        tiles.add(column(3));
        assertEquals(20000,posted.pack(result,input,GlassTiles.CAP));
        var old=result[0];
        posted.clear();
        posted.add(100,50,5,1,1,0,0);
        posted.pack(result,input,GlassTiles.CAP);
        assertSame(old,result[0]);
    }

    @Test public void invalidAndExcessPanelsFallBack() {
        assertEquals(-1,tiles.add(new GlassTiles.Shape(Float.NaN,200,6,1,1,0,0)));
        for(int i=0;i<64;i++) assertEquals(i,tiles.add(column(3)));
        assertEquals(-1,tiles.add(column(3)));
        assertTrue(tiles.pack(result,input,Integer.MAX_VALUE)<=GlassTiles.CAP);
        tiles.clear();
        assertEquals(0,tiles.pack(result,input,GlassTiles.CAP));
    }
}
