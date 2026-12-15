package rich.util.render;

import java.nio.ByteBuffer;

/** Row-major optical tiles. Coordinates are local to glass, never to the scene.
 * Each texel contains one packed DXR result. The atlas wraps at 1024 texels. */
final class GlassTiles {
    static final int CAP = 1048576, STRIDE = 1024, MAX = 64, DESCRIPTOR = 40;

    record Shape(float width, float height, float radius, float bevel, float jitter, float cx, float cy) {
        int columns() { return (int)Math.ceil(width*2); }
        int rows() { return (int)Math.ceil(height*2); }
        boolean usable() {
            return width >= .5f && height >= .5f && width <= 32768 && height <= 32768
                    && Float.isFinite(radius+bevel+jitter+cx+cy);
        }
        // Reproject only subpixel changes. Never stretch an unrelated tile over a newly opened panel.
        boolean matches(Shape other) {
            return Math.abs(width-other.width) <= .51f && Math.abs(height-other.height) <= .51f
                    && Math.abs(radius-other.radius) <= .26f && Math.abs(cx-other.cx) < .05f
                    && Math.abs(cy-other.cy) < .05f && bevel==other.bevel && jitter==other.jitter;
        }
    }

    record Tile(Shape shape, int offset, int columns, int rows) {
        void write(ByteBuffer buffer) {
            buffer.putInt(offset).putInt(columns).putInt(rows)
                    .putFloat(shape.width).putFloat(shape.height).putFloat(shape.radius)
                    .putFloat(shape.bevel).putFloat(shape.jitter).putFloat(shape.cx).putFloat(shape.cy);
        }
    }

    final Shape[] requested = new Shape[MAX];
    int count, desired;

    void clear() { count = desired = 0; }

    void snapshot(GlassTiles source) {
        count=source.count;
        desired=source.desired;
        System.arraycopy(source.requested,0,requested,0,count);
    }

    int add(float w,float h,float r,float bevel,float jitter,float cx,float cy) {
        if(count==MAX) return -1;
        Shape old=requested[count];
        if(old!=null && old.width==w && old.height==h && old.radius==r && old.bevel==bevel
                && old.jitter==jitter && old.cx==cx && old.cy==cy) return add(old);
        return add(new Shape(w,h,r,bevel,jitter,cx,cy));
    }

    int add(Shape shape) {
        if (count >= MAX || !shape.usable()) return -1;
        requested[count] = shape;
        desired = (int)Math.min(Integer.MAX_VALUE,desired+(long)shape.columns()*shape.rows());
        return count++;
    }

    /** Reduce both axes proportionally. Never allocate a full-screen intermediate. */
    int pack(Tile[] tiles, ByteBuffer out, int budget) {
        out.clear();
        int cap = Math.clamp(budget,0,CAP);
        if (cap == 0 || count == 0) return 0;
        double scale = Math.min(1, Math.sqrt((double)cap/desired));
        int offset = 0;
        for (int i=0;i<count;i++) {
            Shape s = requested[i];
            int w = (int)(s.columns()*scale), h = (int)(s.rows()*scale);
            if (w == 0 || h == 0 || w*h > cap-offset) {
                tiles[i] = null;
                continue;
            }
            Tile tile = tiles[i];
            if(tile==null || tile.shape!=s || tile.offset!=offset || tile.columns!=w || tile.rows!=h)
                tile=new Tile(s,offset,w,h);
            tile.write(out);
            tiles[i] = tile;
            offset += w*h;
        }
        out.flip();
        return offset;
    }

    static Tile find(Tile[] tiles,int count,int index,Shape shape) {
        if (index < 0) return null;
        if (index < count && tiles[index]!=null && shape.matches(tiles[index].shape)) return tiles[index];
        // Elements can disappear and change order while the worker is in flight.
        for(int i=0;i<count;i++)
            if (tiles[i]!=null && shape.matches(tiles[i].shape)) return tiles[i];
        return null;
    }
}
