package rich.screens.dropdown;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import rich.Initialization;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.setting.implement.BindSetting;
import rich.modules.module.setting.implement.TextSetting;
import rich.util.animations.UiMotion;
import rich.util.render.Render2D;
import java.util.ArrayList;
import java.util.List;

public final class DropdownScreen extends Screen {
    public static final DropdownScreen INSTANCE=new DropdownScreen();
    private final List<CategoryWindow> windows=new ArrayList<>();
    private CategoryWindow dragging, scrolling;
    private boolean searching;
    private String query = "";
    private int matches;
    private float searchOpen, searchFocus, clearHover, searchX, searchY, searchWidth;
    private float blend;
    private final UiMotion.Label matchLabel = new UiMotion.Label(), queryLabel = new UiMotion.Label();
    private final List<CategoryWindow> order = new ArrayList<>();
    private boolean controlHeld;
    private float bridgeVisibility;

    private CategoryWindow bridgeSource;

    private void bridges(rich.util.render.pipeline.BlurPipeline glass) {
        if (glass==null || !LOOK.glass.rtEnabled() || rich.util.render.RtGlass.profile()==null) {
            bridgeVisibility=0;
            bridgeSource=null;
            return;
        }
        if (dragging!=null) bridgeSource=dragging;
        bridgeVisibility=UiMotion.follow(bridgeVisibility,dragging==null?0:1,blend);
        if(bridgeSource==null || bridgeVisibility<.01f) return;
        for(var other:windows) {
            if(other==bridgeSource) continue;
            for(int axis=0;axis<2;axis++) {
                boolean v=axis==1;
                CategoryWindow a=bridgeSource,b=other;
                if(v?a.y>b.y:a.x>b.x){a=other;b=bridgeSource;}
                float start=v?a.y+a.bridgeHeight():a.x+a.width();
                float gap=(v?b.y:b.x)-start;
                if(gap<=0 || gap>=30) continue;
                float lo=v?Math.max(a.x,b.x):Math.max(a.y,b.y);
                float hi=v?Math.min(a.x+a.width(),b.x+b.width()):Math.min(a.y+a.bridgeHeight(),b.y+b.bridgeHeight());
                if(hi-lo<14) continue;
                float length=Math.min(40,(hi-lo)*.72f), cross=(hi+lo-length)*.5f;
                float alpha=bridgeVisibility*entrance*LOOK.glass.opacity.getValue()*(1-gap/30);
                glass.drawBackdropGlass(v?cross:start,v?start:cross,v?length:gap,v?gap:length,
                        v?-2:-1,1,LOOK.panelColor(),alpha,LOOK.glass);
            }
        }
    }

    private void filter(String value) {
        query = value.codePointCount(0, value.length()) > 64
                ? value.substring(0, value.offsetByCodePoints(0, 64)) : value;
        String token = rich.command.SetOptions.key(query);
        matches = 0;
        for (var window : windows) matches += window.filter(token);
    }

    private void searchBar(int vw, int vh) {
        if (searchOpen <= 0) return;
        float width = searchWidth = Math.min(196,vw-8) * (.8f+.2f*searchOpen);
        float x = searchX = (vw-width)*.5f, y = searchY = vh-23+12*(1-searchOpen);
        float opacity = entrance*searchOpen;
        float mx = mouseX/scale(), my = mouseY/scale();
        clearHover = UiMotion.follow(clearHover,mx>=x+width-18 && mx<=x+width && my>=y && my<=y+19?1:0,blend);
        Render2D.rect(x, y, width, 19, DropdownAppearance.opacity(LOOK.panelColor() | 0xFF000000, opacity), 6);
        Render2D.outline(x, y, width, 19, 0.35f+.4f*searchFocus, DropdownAppearance.opacity(LOOK.accentColor(), opacity), 6);
        String label = query.isEmpty() ? "Поиск модулей и настроек" : query;
        while (!label.isEmpty() && LOOK.typeface().getWidth(label, 6) > width - 46)
            label = label.substring(label.offsetByCodePoints(0, 1));
        if (searching) {
            float caret = LOOK.animations.isValue()?.6f+.4f*(float)Math.cos(System.nanoTime()*6.2831853e-9):1;
            Render2D.rect(x+6+(query.isEmpty()?0:LOOK.typeface().getWidth(label,6)+2),y+5,.65f,8,
                    DropdownAppearance.opacity(LOOK.accentColor(),caret*opacity),.25f);
        }
        if (clearHover>0) Render2D.rect(x+width-16,y+3,13,13,DropdownAppearance.opacity(LOOK.accentColor(),.24f*clearHover*opacity),6);
        ControlMotion.text(queryLabel,label,LOOK.typeface(),x+7,y+6,6,DropdownAppearance.opacity(query.isEmpty()?LOOK.dim():LOOK.ink(),opacity),blend);
        ControlMotion.text(matchLabel,Integer.toString(matches),LOOK.typeface(),x+width-31,y+6,6,DropdownAppearance.opacity(LOOK.accentColor(),opacity),blend);
        LOOK.typeface().draw("x", x + width - 12, y + 5, 7, DropdownAppearance.opacity(LOOK.ink(), opacity));
    }
    private float dragX,dragY;
    private int mouseX,mouseY;
    private static final DropdownAppearance LOOK = DropdownAppearance.INSTANCE;
    private long closingAt;
    private float entrance = 1;
    private float closeFrom, openFrom;
    private int layoutWidth, layoutHeight, layoutStride;
    private long openedAt;
    private long lastFrame;
    private DropdownScreen(){super(Text.literal("Aegis Dropdown"));}

    @Override protected void init(){
        super.init();
        openedAt = lastFrame = System.nanoTime();
        closingAt = 0;
        openFrom = 0;
        entrance = LOOK.animations.isValue() ? 0 : 1;
        dragging = scrolling = null;
        searching = controlHeld = false;
        searchOpen = searchFocus = 0;
        filter("");
        windows.forEach(window -> window.rows.forEach(ModuleRow::clearFocus));
        if(windows.isEmpty()){
            for (ModuleCategory category : ModuleCategory.values()) {
                CategoryWindow window = new CategoryWindow(category, 0, 0);
                for (var module : Initialization.getInstance().getManager().getModuleRepository().modules()) {
                    if (module.getCategory() == category) window.rows.add(new ModuleRow(module));
                }
                if (!window.rows.isEmpty()) windows.add(window);
            }
            CategoryWindow appearance = new CategoryWindow("Experimental", false);
            ModuleRow appearanceRow = new ModuleRow(new ExperimentalSection(LOOK));
            appearanceRow.expanded = true;
            appearance.rows.add(appearanceRow);
            appearance.rows.add(new ModuleRow(new ExperimentalSection(rich.modules.impl.render.Hud.getInstance())));
            windows.add(appearance);
            order.addAll(windows);
        }
        layout(false);
    }

    private void layout(boolean force) {
            if (windows.isEmpty()) return;
            int stride = (int)Math.ceil(CategoryWindow.WIDTH*LOOK.size.getValue()/104f)+CategoryWindow.GAP;
            int viewWidth = client.getWindow().getWidth() / 2;
            int viewHeight = client.getWindow().getHeight() / 2;
            if (!force && layoutWidth == viewWidth && layoutHeight == viewHeight && layoutStride == stride) return;
            layoutWidth = viewWidth;
            layoutHeight = viewHeight;
            layoutStride = stride;
            int columns = Math.max(1, Math.min(windows.size(), (viewWidth - 12) / stride));
            int rowCount = Math.max(1, (windows.size() + columns - 1) / columns);
            int rowHeight = Math.min(285, Math.max(CategoryWindow.HEADER + 12, (viewHeight - 22) / rowCount));
            int left = Math.max(4, (viewWidth - columns * stride + CategoryWindow.GAP) / 2);
            for (int i = 0; i < windows.size(); i++) {
                order.get(i).place(left+i%columns*stride,14+i/columns*rowHeight,rowHeight-CategoryWindow.HEADER-6);
            }
    }
    private float scale(){return 2f/client.getWindow().calculateScaleFactor(client.options.getGuiScale().getValue(),client.forcesUnicodeFont());}
    @Override public void render(DrawContext ctx,int mx,int my,float delta){this.mouseX=mx;this.mouseY=my;}
    public void renderOverlay(DrawContext ctx,RenderTickCounter tick){
        if (!controlHeld) layout(false);
        float s=scale(),mx=mouseX/s,my=mouseY/s;
        ctx.createNewRootLayer();
        ctx.getMatrices().pushMatrix();ctx.getMatrices().scale(s,s);
        int vw=client.getWindow().getWidth()/2,vh=client.getWindow().getHeight()/2;
        long now = System.nanoTime();
        float speed = LOOK.speed.getValue() / 100f;
        float elapsed = Math.clamp((now - openedAt) * speed / 220_000_000f, 0, 1);
        boolean animate = LOOK.animations.isValue();
        entrance = animate ? UiMotion.mix(openFrom,1,LOOK.ease(elapsed)) : 1;
        if (closingAt != 0) {
            float close = Math.clamp((now - closingAt) * speed / 180_000_000f, 0, 1);
            entrance = animate ? closeFrom * (1 - LOOK.ease(close)) : 0;
            if (entrance <= 0) {
                ctx.getMatrices().popMatrix();
                super.close();
                return;
            }
        }
        blend = animate ? 1 - (float) Math.exp(-Math.min((now - lastFrame) * speed / 45_000_000f, 5f)) : 1;
        lastFrame = now;
        LOOK.animatePalette(blend);
        searchOpen = UiMotion.follow(searchOpen,searching || !query.isEmpty()?1:0,blend);
        searchFocus = UiMotion.follow(searchFocus,searching?1:0,blend);
        for (var window : windows) window.animateLayout(blend,vw,vh,window==dragging);
        Render2D.rect(0, 0, vw, vh, DropdownAppearance.opacity(LOOK.veil(), entrance));
        var renderer = Initialization.getInstance().getManager().getRenderCore();
        var glass = renderer.getBlurPipeline();
        boolean captured = entrance > 0.001f && LOOK.glass.samplesWorld()
                && glass.captureBackdrop(renderer.getKawaseBlurPipeline(), LOOK.glass.kawase.getInt(), LOOK.glass.kawaseSpread.getValue());
        CategoryWindow hovered = null;
        for (int i = windows.size() - 1; i >= 0; i--) {
            if (windows.get(i).contains(mx, my)) {
                hovered = windows.get(i);
                break;
            }
        }
        int contentBottom = vh - Math.round(19*searchOpen);
        bridges(captured?glass:null);
        for (CategoryWindow window : windows) {
            float delay = .024f*order.indexOf(window);
            float local = Math.clamp((entrance-delay)/(1-delay),0,1);
            window.draw(ctx,window==hovered?mx:-1,my,contentBottom,blend,local,captured?glass:null);
        }
        searchBar(vw, vh);
        if (ModuleRow.SHOW_LOAD_BADGES) {
            String legend = "C CPU   G GPU   0 none   1 low   2 medium   3 high   - unknown";
            float legendWidth = LOOK.typeface().getWidth(legend, 5.5f);
            float legendX = (vw - legendWidth) / 2f;
            Render2D.rect(legendX - 5, vh - 14, legendWidth + 10, 11,
                    DropdownAppearance.opacity(LOOK.panelColor(), entrance), 4);
            LOOK.typeface().draw(legend, legendX, vh - 11, 5.5f,
                    DropdownAppearance.opacity(LOOK.ink(), entrance));
        }
        ctx.getMatrices().popMatrix();
    }
    @Override public boolean mouseClicked(Click click,boolean doubled){
        if (closingAt != 0) return true;
        float s=scale();double mx=click.x()/s,my=click.y()/s;
        for (CategoryWindow window : windows) for (ModuleRow row : window.rows) {
            if (row.focused instanceof BindSetting bind && click.button() > 0) {
                bind.setType(0).setKey(click.button());
                row.clearFocus();
                return true;
            }
            row.clearFocus();
        }
        if ((searching || !query.isEmpty()) && mx>=searchX && mx<searchX+searchWidth
                && my>=searchY && my<searchY+19) {
            searching = mx<searchX+searchWidth-18;
            if (!searching) filter("");
            return true;
        }
        searching = false;
        for(int i=windows.size()-1;i>=0;i--){
            CategoryWindow w=windows.get(i);
            if(!w.contains(mx,my))continue;
            windows.remove(i);windows.add(w);
            if(w.header(mx,my)){
                w.press(mx);
                if(click.button()==1)w.collapsed=!w.collapsed;
                if(click.button()==0){dragging=w;dragX=(float)mx-w.x;dragY=(float)my-w.y;}
                return true;
            }
            if (click.button() == 0 && w.grabScroll(mx, my)) { scrolling = w; return true; }
            controlHeld = click.button()==0;
            return w.click(mx,my,click.button());
        }
        return true;
    }
    @Override public boolean mouseReleased(Click click){controlHeld = false; dragging = scrolling = null; windows.forEach(window -> window.rows.forEach(ModuleRow::release)); return true;}
    @Override public boolean mouseDragged(Click click,double dx,double dy){
        if (closingAt != 0) return true;
        float s=scale();double mx=click.x()/s,my=click.y()/s;
        if (scrolling != null) { scrolling.moveScroll(my); return true; }
        if (dragging!=null) {
            dragging.move((float)Math.clamp(mx-dragX,0,Math.max(0,client.getWindow().getWidth()/2f-dragging.width())),
                    (float)Math.clamp(my-dragY,0,Math.max(0,client.getWindow().getHeight()/2f-CategoryWindow.HEADER)));
            return true;
        }
        if (click.button() == 0) {
            for (CategoryWindow window : windows) for (ModuleRow row : window.rows) {
                if (row.drag(mx)) return true;
            }
        }
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if (closingAt != 0) return true;
        float s=scale();for(int i=windows.size()-1;i>=0;i--){CategoryWindow w=windows.get(i);if(w.contains(x/s,y/s)){w.wheel(vertical);return true;}}return true;
    }
    @Override public boolean keyPressed(KeyInput input){
        if (closingAt != 0) {
            if (input.key()==GLFW.GLFW_KEY_DELETE) {
                openFrom = entrance;
                openedAt = System.nanoTime();
                closingAt = 0;
            }
            return true;
        }
        for(CategoryWindow w:windows)for(ModuleRow row:w.rows) {
            if (row.bindingModule) {
                if (input.key() != GLFW.GLFW_KEY_ESCAPE) {
                    row.module.setKey(input.key() == GLFW.GLFW_KEY_DELETE ? -1 : input.key());
                    row.module.setType(1);
                }
                row.clearFocus();
                return true;
            }
            if (row.focused instanceof BindSetting bind) {
                if (input.key() != GLFW.GLFW_KEY_ESCAPE) {
                    bind.setType(1).setKey(input.key() == GLFW.GLFW_KEY_DELETE ? -1 : input.key());
                }
                row.clearFocus();
                return true;
            }
            if(row.focused instanceof TextSetting text){
                if(input.key()==GLFW.GLFW_KEY_ESCAPE||input.key()==GLFW.GLFW_KEY_ENTER){row.focused=null;return true;}
                if ((input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
                    String value = text.getText() == null ? "" : text.getText();
                    if (input.key() == GLFW.GLFW_KEY_C || input.key() == GLFW.GLFW_KEY_X)
                        client.keyboard.setClipboard(value);
                    if (input.key() == GLFW.GLFW_KEY_X || input.key() == GLFW.GLFW_KEY_BACKSPACE) text.setText("");
                    if (input.key() == GLFW.GLFW_KEY_V) {
                        String paste = client.keyboard.getClipboard().lines().findFirst().orElse("");
                        int room = Math.max(0, (text.getMax() > 0 ? text.getMax() : 4096) - value.length());
                        int end = Math.min(room, paste.length());
                        if (end > 0 && Character.isHighSurrogate(paste.charAt(end-1))) end--;
                        text.setText(value + paste.substring(0,end));
                    }
                    return true;
                }
                if(input.key()==GLFW.GLFW_KEY_BACKSPACE&&text.getText()!=null&&!text.getText().isEmpty())text.setText(text.getText().substring(0,text.getText().offsetByCodePoints(text.getText().length(),-1)));
                return true;
            }
        }
        if (input.key() == GLFW.GLFW_KEY_F && (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            searching = true;
            filter(query);
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE && (searching || !query.isEmpty())) {
            searching = false;
            filter("");
            return true;
        }
        if (searching && input.key() != GLFW.GLFW_KEY_DELETE) {
            boolean ctrl = (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
            if (ctrl && input.key() == GLFW.GLFW_KEY_V) {
                String paste = client.keyboard.getClipboard().lines().findFirst().orElse("");
                filter(query + paste);
            } else if (input.key() == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
                filter(ctrl ? "" : query.substring(0, query.offsetByCodePoints(query.length(), -1)));
            } else if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
                searching = false;
            }
            return true;
        }
        if(input.key()==GLFW.GLFW_KEY_HOME){layout(true);return true;}
        if(input.key()==GLFW.GLFW_KEY_ESCAPE||input.key()==GLFW.GLFW_KEY_DELETE){close();return true;}return super.keyPressed(input);
    }
    @Override public boolean charTyped(CharInput input){
        if (closingAt != 0) return true;
        if (searching) {
            if (query.codePointCount(0, query.length()) < 64 && !Character.isISOControl(input.codepoint()))
                filter(query + new String(Character.toChars(input.codepoint())));
            return true;
        }
        for(CategoryWindow w:windows)for(ModuleRow row:w.rows)if(row.focused instanceof TextSetting t){
            String value=t.getText()==null?"":t.getText();
            if(t.getMax()<=0||value.length()<t.getMax())t.setText(value+new String(Character.toChars(input.codepoint())));
            return true;
        }return false;
    }
    @Override public void close() {
        if (closingAt == 0) {
            closeFrom = entrance;
            closingAt = System.nanoTime();
        }
    }

    @Override public boolean shouldPause(){return false;}
}
