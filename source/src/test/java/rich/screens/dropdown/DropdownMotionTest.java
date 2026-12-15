package rich.screens.dropdown;

import org.junit.Test;
import rich.modules.impl.render.Hud;
import rich.modules.module.setting.implement.GroupSetting;
import static org.junit.Assert.*;

public class DropdownMotionTest {
    @Test public void collapsingGroupRetainsRowsAndCanReverseMidway() {
        var hud = new Hud();
        hud.mode.selected("Experimental");
        var section = new ExperimentalSection(hud);
        var row = new ModuleRow(section);
        var group = (GroupSetting)section.get("Live HUD");
        row.expanded = true;
        row.animate(1,99);
        float closed = row.height();
        assertTrue(closed>ModuleRow.ROW_HEIGHT);
        section.toggle(group);
        row.animate(.25f,99);
        float opening = row.height();
        row.animate(1,99);
        float open = row.height();
        assertTrue(closed<opening && opening<open);
        section.toggle(group);
        row.animate(.25f,99);
        float closing = row.height();
        assertTrue(closed<closing && closing<open);
        section.toggle(group);
        row.animate(.25f,99);
        assertTrue(closing<row.height() && row.height()<open);
        row.match(false);
        row.animate(.5f,99);
        assertTrue(row.height()>0 && row.height()<open*.6f);
        row.animate(1,99);
        assertEquals(0,row.height(),0);
        row.match(true);
        row.animate(1,99);
        assertEquals(open,row.height(),.001);
    }

    @Test public void hiddenControlsLoseInputBeforeTheirExitEnds() {
        var c = new ControlMotion();
        c.step(true,true,true,1);
        assertEquals(0,c.channel(0,0),0);
        c.step(false,false,false,.25f);
        assertFalse(c.shown);
        assertEquals(.75f,c.presence,0);
        assertEquals(.75f,c.focus,0);
        assertEquals(.75f,c.expansion,0);
        assertEquals(.4375f,c.channel(0,1),0);
        c.step(true,true,true,1);
        assertEquals(1,c.channel(0,1),0);
    }
}
