package rich.screens.dropdown;

import net.minecraft.client.gui.DrawContext;
import rich.modules.module.category.ModuleCategory;
import rich.util.render.Render2D;
import rich.util.render.pipeline.BlurPipeline;
import rich.util.render.shader.Scissor;
import rich.util.animations.UiMotion;
import rich.util.render.UiPose;
import java.util.ArrayList;
import java.util.List;

public final class CategoryWindow {
    private final String title;
    private final boolean showCount;
    public final List<ModuleRow> rows = new ArrayList<>();
    private List<ModuleRow> visibleRows = rows;
    private float beforeSearch;
    private boolean wasCollapsed;
    private float trackY, travel, thumbY, thumbHeight, grabOffset, scrollRange;

    int filter(String query) {
        if (!showCount) return 0;
        if (query.isEmpty()) {
            if (visibleRows != rows) {
                scroll = beforeSearch;
                collapsed = wasCollapsed;
            }
            visibleRows = rows;
        } else {
            if (visibleRows == rows) {
                beforeSearch = scroll;
                wasCollapsed = collapsed;
            }
            visibleRows = rows.stream().filter(row -> row.matches(query)).toList();
            scroll = 0;
            collapsed = false;
        }
        for (ModuleRow row : rows) row.match(visibleRows.contains(row));
        return visibleRows.size();
    }

    boolean grabScroll(double mx, double my) {
        if (travel <= 0 || mx < x + width() - 5 || my < trackY || my > trackY + travel + thumbHeight) return false;
        grabOffset = my >= thumbY && my <= thumbY + thumbHeight ? (float) my - thumbY : thumbHeight / 2;
        moveScroll(my);
        return true;
    }

    void moveScroll(double my) {
        if (travel > 0) scroll = displayScroll = -scrollRange * (float) Math.clamp((my - grabOffset - trackY) / travel, 0, 1);
    }

    public float x, y;
    public static final int WIDTH = 104;
    private static final DropdownAppearance LOOK = DropdownAppearance.INSTANCE;
    public static final int HEADER = 18;
    public static final int GAP = 6;
    public float maxBodyHeight = 230;
    private float displayScroll;
    private float goalX, goalY, goalHeight;
    private boolean placed;
    private float pick, thumbHover, thumbShown, iconReveal, countReveal;
    private float badgeWidth = Float.NaN, josefinAmount = Float.NaN;
    private final UiMotion.Label counter = new UiMotion.Label();
    private final ControlMotion headerClick = new ControlMotion();

    void place(float px,float py,float body) {
        goalX = px;
        goalY = py;
        goalHeight = body;
        if (!placed) {
            x=px; y=py; maxBodyHeight=body;
            placed=true;
        }
    }

    void move(float px,float py) { goalX=x=px; goalY=y=py; }

    void animateLayout(float blend,int vw,int vh,boolean held) {
        goalX = Math.clamp(goalX,0,Math.max(0,vw-width()));
        goalY = Math.clamp(goalY,0,Math.max(0,vh-HEADER));
        x = UiMotion.follow(x,goalX,blend);
        y = UiMotion.follow(y,goalY,blend);
        maxBodyHeight = UiMotion.follow(maxBodyHeight,goalHeight,blend);
        pick = UiMotion.follow(pick,held?1:0,blend);
    }
    void press(double mx) { headerClick.click((float)mx-x); }

    private float highlightX, highlightY, highlightPower, headerHover;
    private float fold = 1;
    public boolean collapsed;
    public float scroll;
    private float visibleHeight;
    float bridgeHeight() { return HEADER + visibleHeight; }
    private float contentHeight;

    public CategoryWindow(ModuleCategory category, float x, float y) {
        this(category.getReadableName(), true);
        this.x = x;
        this.y = y;
    }

    public CategoryWindow(String title, boolean showCount) {
        this.title = title;
        this.showCount = showCount;
    }
    public void draw(DrawContext context, float mx, float my, int viewHeight, float blend, float entrance, BlurPipeline glass) {
        contentHeight = 0;
        for (ModuleRow row : rows) {
            row.animate(blend,width()-5);
            contentHeight += row.height();
        }
        fold += ((collapsed ? 0f : 1f) - fold) * blend;
        if (collapsed && fold < 0.003f) fold = 0;
        float body = Math.min(contentHeight, Math.min(maxBodyHeight, Math.max(0, viewHeight - y - HEADER - (ModuleRow.SHOW_LOAD_BADGES ? 17 : 8))));
        visibleHeight = body * fold * entrance;
        float minScroll = Math.min(0, body - contentHeight);
        scroll = Math.clamp(scroll, minScroll, 0);
        displayScroll = Math.clamp(displayScroll + (scroll - displayScroll) * blend, minScroll, 0);
        float height = HEADER + visibleHeight;
        float width = width();
        float radius = LOOK.glass.radius.getValue() + pick*.8f;
        float opacity = entrance * LOOK.glass.opacity.getValue();
        Render2D.rect(x - 2-pick,y+3+pick,width+4+2*pick,height+2+pick, fade(0x39000000, opacity * LOOK.glass.depth.getValue()), radius + 1);
        Render2D.rect(x - 1, y + 2, width + 2, height + 1, fade(0x65000000, opacity * LOOK.glass.depth.getValue()), radius);
        boolean inside = contains(mx, my);
        headerHover += ((header(mx, my) ? 1f : 0f) - headerHover) * blend;
        if (inside) {
            float follow = highlightPower < 0.02f ? 1 : blend;
            highlightX += (mx - x - highlightX) * follow;
            highlightY += (my - y - highlightY) * follow;
        }
        highlightPower += ((inside ? LOOK.pointerLight.getValue() : 0) - highlightPower) * blend;
        if (glass != null) {
            LOOK.glass.flex(entrance - 1 + 0.1f * headerHover);
            LOOK.glass.pointer(highlightX, highlightY, highlightPower);
            glass.drawBackdropGlass(x, y, width, height, radius, LOOK.glass.frost.getValue(), LOOK.panelColor(), opacity, LOOK.glass);
        } else {
            Render2D.rect(x, y, width, height, fade(LOOK.panelColor(), opacity), radius);
        }
        if (LOOK.glass.outline.getValue() > 0) Render2D.outline(x, y, width, height, LOOK.glass.outline.getValue(), fade(LOOK.accentColor(), opacity * LOOK.glass.rim.getValue()), radius);
        if (LOOK.animations.isValue()) LOOK.glass.drawSweep(x, y, width, height, radius, LOOK.accentColor(), opacity);
        if (LOOK.glass.innerRim.isValue() && height > HEADER + 2) {
            Render2D.outline(x + 1, y + 1, width - 2, height - 2, 0.35f,
                    fade(LOOK.ink(), opacity * 0.14f), Math.max(0, radius - 1));
        }
        headerClick.step(true,!collapsed,false,blend);
        headerClick.paint(x+1,y+1,width-2,HEADER-1,header(mx,my),LOOK.accentColor());
        float headerLight = LOOK.glass.highlight.getValue() * (0.85f + 0.15f * headerHover);
        int headerTint = LOOK.headerColor();
        int[] header = {
                fade(headerTint, opacity * headerLight), fade(LOOK.headerEnd(), opacity * headerLight * 0.8f),
                fade(LOOK.headerEnd(), opacity * headerLight * 0.34f), fade(headerTint, opacity * headerLight * 0.54f)
        };
        Render2D.gradientRect(x + 1, y + 1, width - 2, HEADER - 1, header, Math.max(0, radius - 1), Math.max(0, radius - 1), 2, 2);
        Render2D.rect(x + 5, y + HEADER - 0.5f, width - 10, 0.5f,
                fade(LOOK.accentColor(), entrance * 0.22f));
        boolean josefin = LOOK.josefin.isValue() && title.chars().allMatch(c -> c >= 32 && c < 127);
        josefinAmount = UiMotion.follow(josefinAmount,josefin?1:0,blend);
        var heading = rich.util.render.font.Fonts.JOSEFIN;
        String icon = switch (title) {
            case "Combat" -> "a";
            case "Movement" -> "b";
            case "Render" -> "c";
            case "Player" -> "d";
            case "Misc" -> "e";
            case "Jenro" -> "f";
            default -> "g";
        };
        float size = 9.5f;
        // Reserve room for the collapse button even at the smallest panel scale.
        float available = width - 23;
        if (josefinAmount > 0 && heading.getWidth(title, size) > available)
            size *= available / heading.getWidth(title, size);
        float titleWidth = UiMotion.mix(LOOK.typeface().getWidth(title,7),heading.getWidth(title,size),josefinAmount);
        boolean drawIcon = LOOK.icons.isValue() && showCount && titleWidth < width - 58;
        iconReveal = UiMotion.follow(iconReveal,drawIcon?1:0,blend);
        if (iconReveal>0) rich.util.render.font.Fonts.CATEGORY_ICONS.draw(icon,x+5,y+5,6+2*iconReveal,fade(LOOK.accentColor(),entrance*iconReveal));
        float titleX = x + 7 + 9*iconReveal + headerHover;
        if (josefinAmount>0) heading.draw(title,titleX,y+HEADER*.5f-size*.60f,size,fade(LOOK.ink(),entrance*josefinAmount));
        if (josefinAmount<1) LOOK.typeface().draw(title,titleX,y+6,7,fade(LOOK.ink(),entrance*(1-josefinAmount)));
        countReveal = UiMotion.follow(countReveal,showCount && !LOOK.counts.isSelected("Hidden")?1:0,blend);
        if (countReveal>0) {
            String count = LOOK.counts.isSelected("Active / Total")
                    ? visibleRows.stream().filter(ModuleRow::enabled).count() + "/" + visibleRows.size() : Integer.toString(visibleRows.size());
            float labelWidth = badgeWidth = UiMotion.follow(badgeWidth,LOOK.typeface().getWidth(count,5.5f),blend);
            float badgeX = x + width - 19 - labelWidth - 6;
            Render2D.rect(badgeX, y + 4, labelWidth + 6, 10, fade(LOOK.accentColor(), entrance * 0.16f * countReveal), 3);
            ControlMotion.text(counter,count,LOOK.typeface(),badgeX+3,y+6,5.5f,fade(LOOK.ink(),entrance*.9f*countReveal),blend);
        }
        Render2D.rect(x + width - 11, y + 8, 5, 1, fade(LOOK.accentColor(), entrance));
        if (fold<.999f) Render2D.rect(x+width-9,y+6+2.5f*fold,1,5*(1-fold),fade(LOOK.accentColor(),entrance*(1-fold)));
        travel = 0;
        if (visibleHeight < 0.5f) return;
        Scissor.enable(x + 2, y + HEADER, width - 4, visibleHeight, 2f);
        try (var fade = UiPose.fade(entrance*fold)) {
            float rowY = y + HEADER + displayScroll;
            float hoverY = my >= y + HEADER && my < y + height ? my : Float.NEGATIVE_INFINITY;
            for (ModuleRow row : rows) {
                float rowHeight = row.height();
                if (rowHeight > .01f && rowY + rowHeight > y + HEADER && rowY < y + height) {
                    row.draw(context, x + 2, rowY, width - 5, mx, hoverY);
                } else {
                    row.clearHitboxes();
                }
                rowY += rowHeight;
            }
        } finally { Scissor.disable(); }

        thumbShown = UiMotion.follow(thumbShown,contentHeight>body?1:0,blend);
        if (body > 0 && contentHeight > body) {
            float trackHeight = Math.max(0, visibleHeight - 5);
            thumbHeight = Math.min(trackHeight, Math.max(8, trackHeight * body / contentHeight));
            float offset = (trackHeight - thumbHeight) * displayScroll / minScroll;
            travel = trackHeight - thumbHeight;
            trackY = y + HEADER + 2;
            thumbY = trackY + offset;
            scrollRange = -minScroll;
            float trackX = x + width - 3;
            Render2D.rect(trackX, y + HEADER + 2, 1, trackHeight, fade(LOOK.ink(), entrance * 0.12f), 1);
            thumbHover = UiMotion.follow(thumbHover,mx>=trackX-2 && mx<=trackX+3?1:0,blend);
            Render2D.rect(trackX-thumbHover,thumbY,1+thumbHover,thumbHeight,
                    fade(LOOK.accentColor(),entrance*thumbShown*(.6f+.36f*thumbHover)),1);
        }
    }

    public float width() { return WIDTH * LOOK.displaySize() / 104f; }

    private static int fade(int color, float alpha) {
        return ((int) ((color >>> 24) * alpha) << 24) | (color & 0xFFFFFF);
    }

    public boolean contains(double mx,double my){return mx>=x&&mx<x+width()&&my>=y&&my<y+HEADER+visibleHeight;}
    public boolean header(double mx,double my){return mx>=x&&mx<x+width()&&my>=y&&my<y+HEADER;}
    public boolean click(double mx,double my,int button){
        if(!collapsed&&my>=y+HEADER&&my<y+HEADER+visibleHeight){
            for(ModuleRow row:visibleRows)if(row.click(mx,my,button))return true;
        }
        return contains(mx,my);
    }
    public void wheel(double amount){scroll=Math.clamp(scroll+(float)amount*24,Math.min(0,visibleHeight-contentHeight),0);}
}
