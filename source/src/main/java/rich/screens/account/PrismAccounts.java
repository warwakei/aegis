package rich.screens.account;

import rich.screens.menu.PrismMenu;
import rich.util.render.Render2D;
import rich.util.render.font.Font;
import rich.util.render.font.Fonts;
import rich.util.render.shader.Scissor;

import java.util.IdentityHashMap;
import java.util.List;

/** Drawing only. The existing MainMenuScreen owns the field, list ordering and all hit targets. */
final class PrismAccounts {
    private static final int PAPER = 0xF5F7FF, SOFT = 0xC2C8DF, INK = 0x080C20;
    private static final int MINT = 0x74F4CC, CORAL = 0xFFA3B6, GOLD = 0xFFDB8B;
    private static final float CARD = 40, GAP = 5;

    private final AccountRenderer renderer;
    private final IdentityHashMap<AccountEntry, Motion> cards = new IdentityHashMap<>();
    private long clock;
    private float response, focus, add, random, clear;
    private String current = "";
    private static final class Motion {
        float hot, pin, remove, selected;
        long seen;
    }

    PrismAccounts(AccountRenderer renderer) {
        this.renderer = renderer;
    }

    private static int ink(int color, float alpha) {
        return (Math.round(Math.clamp(alpha, 0f, 1f) * 255) << 24) | (color & 0xFFFFFF);
    }

    private static void wash(float x, float y, float w, float h, float radius, int first, int last) {
        Render2D.gradientRect(x, y, w, h, new int[]{first, last, last, first}, radius);
    }

    private static String fit(Font font, String text, float size, float width, boolean tail) {
        if (text == null) return "";
        if (font.getWidth(text, size) <= width) return text;
        int n = text.length();
        float dots = font.getWidth("...", size);
        while (n > 0) {
            String part = tail ? text.substring(text.length()-n) : text.substring(0,n);
            if (font.getWidth(part, size) + dots <= width) return tail ? "..." + part : part + "...";
            n--;
        }
        return "...";
    }

    private float move(float value, boolean target) {
        return value + ((target ? 1f : 0f) - value) * response;
    }

    private static void status(float x, float y, int color, float alpha, float t) {
        float radius = 3.6f + .8f * t;
        Render2D.rect(x-radius, y-radius, radius*2, radius*2, ink(color,alpha*.19f), radius);
        Render2D.rect(x-1.6f, y-1.6f, 3.2f, 3.2f, ink(color,alpha), 1.6f);
    }

    private static void separator(float x, float y, float w, float alpha) {
        wash(x, y, w, .55f, .25f, ink(PrismMenu.accent(),alpha*.43f), ink(PAPER,alpha*.05f));
    }

    /** Header, entry field and actions stay aligned with the classic menu's fixed click rectangles. */
    void editor(float x, float y, float w, float h, float alpha, String text, boolean focused,
                float mx, float my, long now) {
        long dt = Math.clamp(now - clock, 0L, 160L);
        clock = now;
        response = 1f - (float)Math.exp(-dt / 74.);
        int accent = PrismMenu.accent();
        float fieldW = w - 27;
        float plusX = x + w - 19;
        focus = move(focus, focused);
        add = move(add, renderer.isMouseOver(mx, my, plusX, y + 38, 14, 14));
        random = move(random, renderer.isMouseOver(mx, my, x+5, y+58, w-10, 16));
        clear = move(clear, renderer.isMouseOver(mx, my, x+5, y+79, w-10, 16));

        PrismMenu.panel(x, y, w, h, 11, alpha);
        Fonts.JOSEFIN.draw("Add profile", x+8, y+6, 9.5f, ink(PAPER,alpha));
        separator(x+8, y+22, w-16, alpha);
        Fonts.REGULARNEW.draw("Nickname", x+8, y+26.5f, 6, ink(SOFT,alpha));
        if (focus > .01f) {
            String count = text.length() + "/32";
            Fonts.REGULARNEW.draw(count, x+w-8-Fonts.REGULARNEW.getWidth(count,5.4f),
                    y+27, 5.4f, ink(accent,alpha*focus));
        }

        Render2D.rect(x+5,y+38,fieldW,14,ink(INK,alpha*.64f),4.5f);
        Render2D.outline(x+5,y+38,fieldW,14,.62f,ink(accent,alpha*(.2f+.64f*focus)),4.5f);
        boolean placeholder = text.isEmpty() && !focused;
        String display = placeholder ? "Enter a name" : fit(Fonts.REGULARNEW,text,6.3f,fieldW-10,focused);
        Fonts.REGULARNEW.draw(display,x+9,y+41.1f,6.3f,ink(placeholder ? SOFT : PAPER,alpha*(placeholder ? .68f : 1)));
        if (focused) {
            float pulse = .65f + .35f*(float)Math.cos(now * .006);
            Render2D.rect(x+10+Fonts.REGULARNEW.getWidth(display,6.3f), y+41.5f, .75f,7,ink(accent,pulse*alpha),.3f);
        }

        float intensity = (text.isEmpty() ? .56f : .91f) + .09f * add;
        wash(plusX,y+38,14,14,4.7f,ink(accent,alpha*intensity),ink(0xB9F5FF,alpha*intensity));
        float arm = 2.8f+.64f*add;
        Render2D.rect(plusX+7-arm,y+44.4f,arm*2,1.2f,ink(INK,alpha),.6f);
        Render2D.rect(plusX+6.4f,y+45-arm,1.2f,arm*2,ink(INK,alpha),.6f);
        action(x+5,y+58,w-10,"Random name",false,alpha,random);
        action(x+5,y+79,w-10,"Clear all",true,alpha,clear);
    }

    private static void action(float x, float y, float w, String label, boolean danger, float alpha, float hot) {
        int tint = danger ? CORAL : PrismMenu.accent();
        wash(x,y,w,16,5,ink(tint,alpha*(.11f+.18f*hot)),ink(tint,alpha*(.05f+.1f*hot)));
        Render2D.outline(x,y,w,16,.55f,ink(tint,alpha*(.18f+.3f*hot)),5);
        Fonts.REGULARNEW.draw(label,x+5+hot,y+4,6.5f,ink(danger ? CORAL : PAPER,alpha));
        Font glyph = danger ? Fonts.GUI_ICONS : Fonts.ICONS;
        glyph.drawCentered(danger ? "O" : "R",x+w-8,y+3-hot*.5f,10,ink(tint,alpha));
    }

    void session(float x, float y, float w, float h, float alpha, String name, String date) {
        current = name == null ? "" : name;
        PrismMenu.panel(x,y,w,h,11,alpha);
        Fonts.JOSEFIN.draw("Active profile",x+8,y+5,8.5f,ink(PAPER,alpha));
        separator(x+8,y+20,w-16,alpha);
        if (current.isEmpty()) {
            Fonts.REGULARNEW.drawCentered("No profile selected",x+w/2,y+34,6.6f,ink(SOFT,alpha));
            return;
        }
        status(x+w-11,y+10.5f,MINT,alpha,(float)Math.sin(clock*.003));
        portrait(current, x+9,y+27,22,alpha,1);
        Fonts.BOLD.draw(fit(Fonts.BOLD,current,6.6f,w-45,false),x+37,y+29,6.6f,ink(PAPER,alpha));
        Fonts.REGULARNEW.draw(fit(Fonts.REGULARNEW,date,5.35f,w-45,false),x+37,y+40,5.35f,ink(SOFT,alpha));
    }

    private void portrait(String name, float x, float y, float size, float alpha, float active) {
        Render2D.rect(x-1.5f,y-1.5f,size+3,size+3,ink(INK,alpha*.68f),5.5f);
        renderer.drawPlayerFace(SkinManager.getSkin(name), x, y, size, ink(0xFFFFFF,alpha));
        Render2D.outline(x-1.5f,y-1.5f,size+3,size+3,.6f,
                ink(active > .01f ? MINT : PAPER,alpha*(.17f+.56f*active)),5.5f);
    }

    void profiles(float x, float y, float w, float h, float alpha, List<AccountEntry> list,
                  float offset, float mx, float my, float scale, int guiScale) {
        PrismMenu.panel(x,y,w,h,11,alpha);
        String heading = "Profiles";
        Fonts.JOSEFIN.draw(heading,x+10,y+6.25f,10,ink(PAPER,alpha));
        String count = Integer.toString(list.size());
        float countW = Math.max(14, Fonts.BOLD.getWidth(count,6.4f)+8);
        float countX = x + 15 + Fonts.JOSEFIN.getWidth(heading,10);
        Render2D.rect(countX,y+7,countW,10,ink(PrismMenu.accent(),alpha*.17f),5);
        Fonts.BOLD.drawCentered(count,countX+countW/2,y+8.1f,6.4f,ink(PrismMenu.accent(),alpha));
        Fonts.REGULARNEW.draw("Back",x+w-49,y+8,6.5f,ink(SOFT,alpha));
        Render2D.outline(x+w-29,y+6.5f,19,11,.5f,ink(SOFT,alpha*.4f),3.7f);
        Fonts.BOLD.drawCentered("ESC",x+w-19.5f,y+8.6f,5.5f,ink(SOFT,alpha));
        separator(x+10,y+23,w-20,alpha);
        if (list.isEmpty()) {
            cards.clear();
            empty(x+w*.5f,y+(h+23)*.5f,alpha);
            return;
        }
        float top = y+28, visible = h-31;
        float cardW = (w-15)*.5f;
        boolean inside = my >= top && my < top+visible;
        int first = Math.max(0, (int)Math.floor(offset/(CARD+GAP))*2);
        Scissor.enable((x+5)*scale,top*scale,(w-10)*scale,visible*scale,guiScale/scale);
        try {
            for (int i=first; i<list.size(); i++) {
                float cardY = top + (i/2)*(CARD+GAP) - offset;
                if (cardY >= top+visible) break;
                if (cardY + CARD <= top) continue;
                float cardX = x+5+(i%2)*(cardW+GAP);
                AccountEntry entry = list.get(i);
                Motion m = cards.computeIfAbsent(entry, ignored -> new Motion());
                m.seen = clock;
                card(cardX,cardY,cardW,entry,alpha,m,mx,my,inside);
            }
        } finally {
            Scissor.disable();
        }
        cards.values().removeIf(m -> m.seen != clock);
        float total = (list.size()+1)/2 * (CARD+GAP) - GAP;
        if (total > visible) {
            float thumb = Math.max(10,visible*visible/total);
            float progress = Math.clamp(offset/(total-visible),0f,1f);
            Render2D.rect(x+w-3.1f,top+progress*(visible-thumb),1.2f,thumb,ink(PrismMenu.accent(),alpha*.65f),.6f);
        }
    }

    private static void empty(float x, float y, float alpha) {
        int accent = PrismMenu.accent();
        for (int i=-1; i<=1; i+=2) {
            Render2D.rect(x-11+i*9,y-22,22,16,ink(accent,alpha*.1f),4);
            Render2D.outline(x-11+i*9,y-22,22,16,.6f,ink(accent,alpha*.29f),4);
        }
        Render2D.rect(x-13,y-25,26,21,ink(0x292D51,alpha*.96f),5);
        Render2D.outline(x-13,y-25,26,21,.7f,ink(accent,alpha*.83f),5);
        Render2D.rect(x-2.6f,y-20,5.2f,5.2f,ink(accent,alpha),2.6f);
        Render2D.rect(x-5,y-13.6f,10,4.5f,ink(accent,alpha),4,4,1,1);
        Fonts.JOSEFIN.drawCentered("No profiles yet",x,y+4,9,ink(PAPER,alpha));
        Fonts.REGULARNEW.drawCentered("Enter a nickname and press Enter",x,y+17,6.6f,ink(SOFT,alpha*.92f));
    }

    private void card(float x, float y, float w, AccountEntry entry, float alpha, Motion m,
                      float mx, float my, boolean inside) {
        float controlY = y+CARD-17;
        boolean pinned = entry.isPinned();
        boolean selected = !current.isEmpty() && current.equals(entry.getName());
        boolean hover = inside && renderer.isMouseOver(mx,my,x,y,w,CARD);
        m.hot = move(m.hot,hover);
        m.selected = move(m.selected,selected);
        m.pin = move(m.pin,hover && renderer.isMouseOver(mx,my,x+w-32,controlY,12,12));
        m.remove = move(m.remove,hover && renderer.isMouseOver(mx,my,x+w-17,controlY,12,12));
        int accent = PrismMenu.accent();
        Render2D.rect(x,y,w,CARD,ink(INK,alpha*.49f),7);
        wash(x,y,w,CARD,7,ink(accent,alpha*(.07f+m.hot*.13f)),ink(PAPER,alpha*(.03f+m.hot*.05f)));
        if (m.selected > .01f) {
            wash(x,y,w,CARD,7,ink(MINT,alpha*.17f*m.selected),ink(MINT,0));
            status(x+w-11,y+11,MINT,alpha*m.selected,0);
        }
        Render2D.outline(x,y,w,CARD,.6f,ink(selected ? MINT : accent,alpha*(.16f+.33f*m.selected+.32f*m.hot)),7);
        float zoom = m.hot*1.1f;
        portrait(entry.getName(),x+8-zoom*.5f,y+8-zoom*.5f,24+zoom,alpha,m.selected);
        String label = fit(Fonts.BOLD,entry.getName(),7.25f,w-58,false);
        Fonts.BOLD.draw(label,x+39,y+9,7.25f,ink(PAPER,alpha));
        String date = fit(Fonts.REGULARNEW,entry.getDate(),5.7f,w-74,false);
        Fonts.REGULARNEW.draw(date,x+39,y+22,5.7f,ink(SOFT,alpha));
        control(x+w-32,controlY,alpha,m.pin,pinned ? GOLD : accent,Fonts.MAINMENUSCREEN,"c",9,pinned);
        control(x+w-17,controlY,alpha,m.remove,CORAL,Fonts.GUI_ICONS,"O",10,false);
    }

    private static void control(float x, float y, float alpha, float hot, int tint, Font font,
                                String glyph, float size, boolean on) {
        float emphasis = on ? 1f : hot;
        Render2D.rect(x,y,12,12,ink(tint,alpha*(.08f+.16f*emphasis)),3.6f);
        Render2D.outline(x,y,12,12,.5f,ink(tint,alpha*(.12f+.45f*emphasis)),3.6f);
        font.drawCentered(glyph,x+6,y+(12-size)*.5f-hot*.5f,size,ink(tint,alpha*(.76f+.24f*emphasis)));
    }
}

