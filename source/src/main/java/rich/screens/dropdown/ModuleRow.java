package rich.screens.dropdown;

import net.minecraft.client.gui.DrawContext;
import rich.modules.module.ModuleStructure;
import rich.modules.module.setting.Setting;
import rich.modules.module.setting.implement.*;
import rich.util.render.Render2D;
import rich.util.render.GlassTheme;
import rich.util.render.font.Fonts;
import rich.util.render.shader.Scissor;
import rich.util.string.KeyHelper;
import java.util.*;
import rich.util.animations.UiMotion;
import rich.util.render.UiPose;

public final class ModuleRow {
    public final ModuleStructure module;
    static final boolean SHOW_LOAD_BADGES = false;
    private final ModuleLoad load;
    public boolean expanded;
    private final Map<Setting, Boolean> open = new IdentityHashMap<>();
    static final float ROW_HEIGHT = 16;
    private static final DropdownAppearance LOOK = DropdownAppearance.INSTANCE;
    public Setting focused;
    public boolean bindingModule;
    private float expansion, hoverAmount, enabledAmount;
    private final Map<Setting,ControlMotion> motion = new IdentityHashMap<>();
    private final List<Setting> layout = new ArrayList<>();
    private final ControlMotion rowMotion = new ControlMotion();
    private final UiMotion.Label bindLabel = new UiMotion.Label();
    private float rowBlend, visibility = 1, descriptionReveal, bindWidth = Float.NaN;
    private List<String> lines = List.of();
    private boolean matching = true;

    void match(boolean value) {
        matching = value;
        if (!value) {
            clearFocus();
            clearHitboxes();
        }
    }

    private void updateLayout(List<Setting> entries, boolean parentShown) {
        for (Setting s : entries) {
            boolean shown = parentShown && (module instanceof ExperimentalSection section
                    ? section.visible(s) : s.isVisible());
            ControlMotion m = motion.get(s);
            if (!shown && m == null) continue;
            if (m == null) {
                m = new ControlMotion();
                motion.put(s,m);
                m.presence = rowBlend >= 1 ? 1 : 0;
            }
            boolean opened = s instanceof GroupSetting g ? g.isValue() : open.getOrDefault(s,false);
            m.step(shown, opened, focused==s || draggingSetting==s, rowBlend);
            if (!shown && (s == focused || s == draggingSetting)) clearFocus();
            if (s instanceof BooleanSetting b) m.toggle = UiMotion.follow(m.toggle,b.isValue()?1:0,rowBlend);
            if (m.presence>0) layout.add(s);
            if (s instanceof GroupSetting group) updateLayout(group.getSubSettings(),shown && opened);
        }
    }
    private boolean hovered;
    private boolean hasSettings;
    private Setting draggingSetting;
    private int colorChannel;

    private List<Setting> controls() {
        List<Setting> result = new ArrayList<>();
        append(result, module.settings());
        return result;
    }

    private void append(List<Setting> result, List<Setting> entries) {
        for (Setting s : entries) {
            if (module instanceof ExperimentalSection section ? !section.visible(s) : !s.isVisible()) continue;
            result.add(s);
            if (s instanceof GroupSetting group && group.isValue()) append(result, group.getSubSettings());
        }
    }

    private List<String> description() {
        String desc = module.getDescription();
        if (!LOOK.descriptions.isValue() || desc == null || desc.isBlank() || desc.equals(module.getName())) return List.of();
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : desc.split("\\s+")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && LOOK.typeface().getWidth(next, 5) > Math.max(70, width - 18)) {
                lines.add(line);
                line = word;
            } else line = next;
        }
        lines.add(line);
        return lines;
    }

    void animate(float blend, float width) {
        rowBlend = blend;
        this.width = width;
        visibility = approach(visibility,matching && !hidden()?1:0,blend);
        rowMotion.step(true, expanded, bindingModule, blend);
        hasSettings = !controls().isEmpty();
        expansion = approach(expansion, expanded && hasSettings ? 1 : 0, blend);
        hoverAmount = approach(hoverAmount, hovered ? 1 : 0, blend);
        enabledAmount = approach(enabledAmount, module.isState() ? 1 : 0, blend);
        hovered = false;
        layout.clear();
        if (expansion > 0) {
            boolean first = motion.isEmpty();
            if (first) rowBlend = 1;
            updateLayout(module.settings(),true);
            rowBlend = blend;
            List<String> next = description();
            descriptionReveal = approach(descriptionReveal,next.isEmpty()?0:1,blend);
            if (!next.isEmpty() || descriptionReveal==0) lines=next;
        }
    }

    private static float approach(float value, float target, float blend) {
        float next = value + (target - value) * blend;
        return Math.abs(next - target) < 0.003f ? target : next;
    }

    private static String fit(String text, float width, float size) {
        if (text == null) return "";
        if (LOOK.typeface().getWidth(text, size) <= width) return text;
        int end = text.length();
        while (end > 0 && LOOK.typeface().getWidth(text.substring(0, end) + "...", size) > width) {
            end = text.offsetByCodePoints(end, -1);
        }
        return text.substring(0, end) + "...";
    }

    void clearFocus() {
        focused = null;
        bindingModule = false;
        draggingSetting = null;
    }
    private float x, y, width, rowY;
    private final Map<Setting, float[]> positions = new IdentityHashMap<>();

    public ModuleRow(ModuleStructure module) {
        this.module = module;
        this.load = ModuleLoad.estimate(module);
    }

    private float settingHeight(Setting s) {
        float reveal = motion.get(s).expansion;
        if (s instanceof SliderSettings || s instanceof TextSetting) return 20;
        if (s instanceof GlassTheme.Picker) return 19 + ThemeMenu.HEIGHT * reveal;
        if (s instanceof SelectSetting sel) return 19 + 11 * sel.getList().size() * reveal;
        if (s instanceof MultiSelectSetting sel) return 19 + 11 * sel.getList().size() * reveal;
        if (s instanceof ColorSetting) return 15 + 44 * reveal;
        return 15;
    }

    boolean enabled() { return module.isState(); }

    boolean matches(String query) {
        if (rich.command.SetOptions.key(module.getName()).contains(query)) return true;
        if (module.getDescription() != null && rich.command.SetOptions.key(module.getDescription()).contains(query)) return true;
        return controls().stream().anyMatch(s -> rich.command.SetOptions.key(s.getName()).contains(query));
    }

    private boolean hidden() {
        return module instanceof ExperimentalSection section && !section.available();
    }

    public float height() {
        if (expansion <= 0) return ROW_HEIGHT * visibility;
        float settingsHeight = 4 + lines.size() * 8 * descriptionReveal;
        for (Setting setting : layout) settingsHeight += settingHeight(setting)*motion.get(setting).presence;
        return (ROW_HEIGHT + settingsHeight * expansion) * visibility;
    }

    public void draw(DrawContext context, float x, float y, float width, float mouseX, float mouseY) {
        if (visibility <= .001f) { clearHitboxes(); return; }
        boolean clip = visibility < 1;
        if (clip) Scissor.enable(x,y,width,height(),2f);
        try (var fade = UiPose.fade(visibility)) {
            drawContent(x,y,width,matching ? mouseX : -1,mouseY);
        } finally {
            if (clip) Scissor.disable();
        }
    }

    private void drawContent(float x, float y, float width, float mouseX, float mouseY) {
        this.x = x;
        this.y = y;
        this.width = width;
        positions.clear();
        hovered = inside(mouseX, mouseY, x, y, width, ROW_HEIGHT);
        float fill = enabledAmount * LOOK.activeFill.getValue() + hoverAmount * LOOK.hoverFill.getValue();
        if (fill > 0) {
            int accent = LOOK.accentColor();
            int left = DropdownAppearance.opacity(accent, fill);
            int right = DropdownAppearance.opacity(LOOK.secondaryColor(), fill * 0.43f);
            Render2D.gradientRect(x + 1, y + 1, width - 2, ROW_HEIGHT - 2,
                    new int[]{left, right, right, left}, 4);
        }
        rowMotion.paint(x+1,y+1,width-2,ROW_HEIGHT-2,hovered,LOOK.accentColor());
        if (enabledAmount > 0) {
            Render2D.rect(x + 2, y + 7.5f-3.5f*enabledAmount, 1, 7*enabledAmount, DropdownAppearance.opacity(LOOK.accentColor(), enabledAmount), 1);
        }
        String bind = bindingModule ? "..." : module.getKey() < 0 ? "" : KeyHelper.getKeyName(module.getKey());
        bindWidth = UiMotion.follow(bindWidth,bind.isEmpty()?0:LOOK.typeface().getWidth(bind,5)+6,rowBlend);
        float right = x + width - (hasSettings ? 14 : 4);
        if (SHOW_LOAD_BADGES && module != LOOK) {
            String cpu = load.cpuLabel();
            String gpu = load.gpuLabel();
            float cpuWidth = LOOK.typeface().getWidth(cpu, 5);
            float gpuWidth = LOOK.typeface().getWidth(gpu, 5);
            float badgeWidth = cpuWidth + gpuWidth + 8;
            float badgeX = right - badgeWidth;
            Render2D.rect(badgeX, y + 3, badgeWidth, 9, 0xA3171423, 3);
            LOOK.typeface().draw(cpu, badgeX + 3, y + 5, 5, ModuleLoad.color(load.cpu()));
            LOOK.typeface().draw(gpu, badgeX + cpuWidth + 5, y + 5, 5, ModuleLoad.color(load.gpu()));
            right = badgeX - 2;
        }
        LOOK.typeface().draw(fit(module.getName(), right - x - bindWidth - 8, 6), x + 6 + hoverAmount - rowMotion.press, y + 5 + rowMotion.press*.55f, 6,
                DropdownAppearance.opacity(LOOK.ink(), .87f+.13f*enabledAmount));
        if (bindWidth > .2f) {
            Render2D.rect(right - bindWidth, y + 3, bindWidth, 9, DropdownAppearance.opacity(LOOK.accentColor(), .18f+.3f*rowMotion.focus), 2);
            ControlMotion.text(bindLabel,bind,LOOK.typeface(),right-bindWidth+3,y+5,5,LOOK.ink(),rowBlend);
        }
        if (hasSettings) {
            indicator(x + width - 11, y + 5, expansion);
        }
        rowY = y + ROW_HEIGHT + 2;
        float reveal = height() - ROW_HEIGHT;
        if (reveal <= 0.5f) return;
        int settingsTop = DropdownAppearance.opacity(LOOK.accentColor(), 0.12f);
        int settingsBottom = DropdownAppearance.opacity(LOOK.panelColor(), 0.77f);
        Render2D.gradientRect(x + 3, y + ROW_HEIGHT, width - 6, reveal - 0.4f,
                new int[]{settingsTop, settingsTop, settingsBottom, settingsBottom}, 4);
        Render2D.rect(x + 4, y + ROW_HEIGHT + 1, 1, reveal - 0.5f, DropdownAppearance.opacity(LOOK.accentColor(), 0.6f), 1);
        Scissor.enable(x + 4, y + ROW_HEIGHT, width - 8, reveal, 2f);
        try {
            for (String line : lines) {
                LOOK.typeface().draw(fit(line, width - 18, 5), x+8, rowY+1, 5, DropdownAppearance.opacity(LOOK.ink(), 0.72f*descriptionReveal));
                rowY += 8*descriptionReveal;
            }
            for (Setting s : layout) {
                ControlMotion m = motion.get(s);
                float h = settingHeight(s) * m.presence;
                if (h < 1) { rowY += h; continue; }
                float visible = Math.min(h, y + ROW_HEIGHT + reveal - rowY);
                if (visible <= 0.5f) break;
                if (expanded && matching && m.shown) positions.put(s, new float[]{rowY, visible});
                Scissor.enable(x + 4, rowY, width - 8, visible, 2f);
                try (var layer = UiPose.fade(m.presence*expansion)) {
                    boolean settingHover = m.shown && inside(mouseX, mouseY, x + 6, rowY, width - 12, visible);
                    m.paint(x+6,rowY,width-12,Math.min(15,visible),settingHover,LOOK.accentColor());
                    int settingFill = DropdownAppearance.opacity(LOOK.accentColor(), LOOK.glass.inset.getValue() * (1+.65f*m.hover+.23f*m.focus));
                    Render2D.rect(x + 6, rowY, width - 12, Math.min(h - 1, visible), settingFill, 3);
                    String name = module instanceof ExperimentalSection section ? section.label(s)
                            : s == module.getHideFromKeybinds() ? "Скрыть в Keybinds" : s.getName();
                    boolean fullWidth = s instanceof SelectSetting || s instanceof MultiSelectSetting || s instanceof TextSetting;
                    LOOK.typeface().draw(fit(name, width - (fullWidth ? 16 : 43), 5.5f), x+8+.6f*m.hover,rowY+3+.45f*m.press,5.5f,LOOK.ink());
                    if (s instanceof GroupSetting group) {
                        if (module instanceof ExperimentalSection section && section.themePicker(group) != null) {
                            String selected = section.themePicker(group).getSelected();
                            String label = fit(selected, width - 54, 5);
                            ControlMotion.text(m.label,label,LOOK.typeface(),x+width-20-LOOK.typeface().getWidth(label,5),
                                    rowY+4,5,LOOK.dim(),rowBlend);
                        }
                        indicator(x + width - 16, rowY + 4, m.expansion);
                    } else if (s instanceof BooleanSetting b) {
                        float amount = m.toggle;
                        float left = x + width - 23;
                        Render2D.rect(left, rowY + 4, 14, 7, DropdownAppearance.opacity(LOOK.ink(), 0.22f), 4);
                        Render2D.rect(left, rowY + 4, 14, 7, DropdownAppearance.opacity(LOOK.accentColor(), amount * 0.85f), 4);
                        float stretch = 5 + 6 * amount*(1-amount) - m.press*.6f;
                        Render2D.rect(left + 1 + (12-stretch)*amount,rowY+5,stretch,5,0xFFEEE4FF,3);
                    } else if (s instanceof SliderSettings v) {
                        float f=(v.getMax()==v.getMin()?0:(v.getValue()-v.getMin())/(v.getMax()-v.getMin()));
                        f = m.channel(0,f);
                        float displayed = v.getMin()+f*(v.getMax()-v.getMin());
                        Fonts.BOLD.draw(String.format(Locale.ROOT,v.isInteger()?"%.0f":"%.2f",displayed),x+width-27,rowY+4,5,LOOK.ink());
                        Render2D.rect(x+8,rowY+13,width-16,3,DropdownAppearance.opacity(LOOK.ink(), 0.22f),2);
                        float traveled = (width - 16) * Math.clamp(f, 0, 1);
                        if (traveled > 0.1f) Render2D.rect(x + 8, rowY + 13, traveled, 3, LOOK.accentColor(), 2);
                        float lift = .5f*m.hover + m.focus*.65f;
                        Render2D.rect(x+6+traveled-lift,rowY+12-lift,4+2*lift,5+2*lift,LOOK.ink(),3);
                    } else if (s instanceof GlassTheme.Picker picker) {
                        ThemeMenu.draw(picker, x, rowY, width, mouseX, mouseY, m, rowBlend);
                    } else if (s instanceof SelectSetting sel) {
                        ControlMotion.text(m.label,fit(sel.getSelected(),width-20,5),LOOK.typeface(),x+8,rowY+11,5,LOOK.dim(),rowBlend);
                        if(m.expansion>0) options(m,mouseX,mouseY,sel.getList(),sel.getSelected()==null?Set.of():Set.of(sel.getSelected()),x,rowY+19);
                    } else if (s instanceof MultiSelectSetting sel) {
                        ControlMotion.text(m.label,fit(sel.getSelected().isEmpty() ? "None" : String.join(", ", sel.getSelected()), width - 24, 5), LOOK.typeface(),x+8,rowY+11,5,LOOK.dim(),rowBlend);
                        if(m.expansion>0) options(m,mouseX,mouseY,sel.getList(),new HashSet<>(sel.getSelected()),x,rowY+19);
                    } else if(s instanceof ColorSetting c) {
                        Render2D.rect(x+width-31,rowY+4,13,7,m.tint.step(c.getColor(),rowBlend),3);
                        if(m.expansion>0) {
                            String[] labels={"Hue","Saturation","Brightness","Alpha"};
                            float[] vals={c.getHue(),c.getSaturation(),c.getBrightness(),c.getAlpha()};
                            for(int i=0;i<4;i++){ float yy=rowY+16+i*10; LOOK.typeface().draw(labels[i],x+8,yy,5,LOOK.dim()); Render2D.rect(x+50,yy+1,width-62,3,DropdownAppearance.opacity(LOOK.ink(), 0.22f),2); Render2D.rect(x+50,yy+1,(width-62)*m.channel(i,vals[i]),3,LOOK.accentColor(),2); }
                        }
                    } else if(s instanceof BindSetting b) {
                        ControlMotion.text(m.label,focused==s?"...":b.getKey()<0?"None":b.getType()==0?"M"+(b.getKey()+1):KeyHelper.getKeyName(b.getKey()),LOOK.typeface(),x+width-30,rowY+5,5,LOOK.dim(),rowBlend);
                    } else if(s instanceof TextSetting t) {
                        Render2D.rect(x+7,rowY+9,width-14,9,DropdownAppearance.opacity(LOOK.ink(), 0.09f),2);
                        String value = t.getText() == null ? "" : t.getText();
                        if (m.focus>0) Render2D.outline(x+7,rowY+9,width-14,9,.5f,DropdownAppearance.opacity(LOOK.accentColor(),m.focus),2);
                        if (focused == s) {
                            while (!value.isEmpty() && LOOK.typeface().getWidth(value+"|",5)>width-22)
                                value = value.substring(value.offsetByCodePoints(0,1));
                            float caret = LOOK.animations.isValue()?.6f+.4f*(float)Math.cos(System.nanoTime()*6.2831853e-9):1;
                            Render2D.rect(x+10+LOOK.typeface().getWidth(value,5),rowY+10,.65f,6,DropdownAppearance.opacity(LOOK.ink(),caret),.3f);
                        } else if (value.isBlank()) value = "...";
                        ControlMotion.text(m.label,fit(value,width-22,5),LOOK.typeface(),x+10,rowY+11,5,LOOK.ink(),rowBlend);
                    } else if(s instanceof ButtonSetting b) {
                        ControlMotion.text(m.label,b.getButtonName()==null?"Run":b.getButtonName(),LOOK.typeface(),x+width-35,rowY+5+m.press,5,LOOK.dim(),rowBlend);
                    }
                    if (s instanceof SelectSetting || s instanceof MultiSelectSetting || s instanceof ColorSetting) {
                        indicator(x + width - 14, rowY + 3, m.expansion);
                    }
                } finally { Scissor.disable(); }
                rowY += h;
            }
        } finally { Scissor.disable(); }
    }
    static void indicator(float x, float y, float amount) {
        int color = LOOK.accentColor();
        Render2D.rect(x, y + 2, 5, 1, color, 0.5f);
        if (amount<1) Render2D.rect(x+2,y+2.5f*amount,1,5*(1-amount),DropdownAppearance.opacity(color,1-amount),.5f);
    }

    private void options(ControlMotion m,float mx,float my,List<String> values,Set<String> selected,float x,float y) {
        for (int i=0; i<values.size(); i++) {
            float top = y+i*11;
            boolean active = selected.contains(values.get(i));
            m.choice(i,active,inside(mx,my,x+7,top,width-14,11),x+7,top,width-14,10);
            LOOK.typeface().draw(fit(values.get(i),width-23,5),x+11,top+3,5,active?LOOK.ink():LOOK.dim());
        }
    }
    public boolean click(double mx,double my,int button) {
        if (hidden() || !matching || visibility<.8f) return false;
        if (inside(mx, my, x, y, width, ROW_HEIGHT)) {
            rowMotion.click((float)mx-x-1);
            if (module instanceof ExperimentalSection) { expanded = !expanded; positions.clear(); }
            else if (button == 2) bindingModule = true;
            else if (hasSettings && (button == 1 || button == 0 && mx >= x + width - 14)) {
                expanded = !expanded;
                if (!expanded) positions.clear();
            }
            else if (button == 0) module.switchState();
            return true;
        }
        for(var e:positions.entrySet()) {
            Setting s=e.getKey(); float yy=e.getValue()[0], h=e.getValue()[1];
            if(!inside(mx,my,x,yy,width,h)) continue;
            if(button!=0) return true;
            motion.get(s).click((float)mx-x-6);
            if(s instanceof GroupSetting g) {
                if (module instanceof ExperimentalSection section) {
                    section.toggle(g);
                    var picker = section.themePicker(g);
                    if (picker != null) open.put(picker, g.isValue());
                }
                else g.setValue(!g.isValue());
                positions.clear();
                return true;
            }
            else if(s instanceof BooleanSetting b) b.setValue(!b.isValue());
            else if(s instanceof SliderSettings v && my >= yy + 10) { draggingSetting = s; setSlider(v,mx); }
            else if(s instanceof GlassTheme.Picker picker) {
                if (my < yy + 19) open.put(s, !open.getOrDefault(s, false));
                else if (open.getOrDefault(s, false) && ThemeMenu.select(picker, my - yy - 19)) open.put(s, false);
            }
            else if(s instanceof SelectSetting v) {
                if(my>=yy+19 && open.getOrDefault(s,false)){ int i=(int)((my-yy-19)/11); if(i<v.getList().size())v.setSelected(v.getList().get(i)); open.put(s,false); }
                else if (my < yy+19) open.put(s,!open.getOrDefault(s,false));
            } else if(s instanceof MultiSelectSetting v) {
                if(my>=yy+19 && open.getOrDefault(s,false)){ int i=(int)((my-yy-19)/11); if(i<v.getList().size()){String val=v.getList().get(i); if(v.isSelected(val))v.getSelected().remove(val);else v.getSelected().add(val);} }
                else if (my < yy+19) open.put(s,!open.getOrDefault(s,false));
            } else if(s instanceof ColorSetting c) {
                if (my >= yy + 15 && open.getOrDefault(s, false)) {
                    draggingSetting = s;
                    colorChannel = Math.clamp((int)((my - yy - 15) / 10), 0, 3);
                    color(c, mx, colorChannel);
                } else if (my < yy+15) open.put(s, !open.getOrDefault(s, false));
            } else if(s instanceof BindSetting || s instanceof TextSetting) focused=s;
            else if(s instanceof ButtonSetting b && b.getRunnable()!=null) b.getRunnable().run();
            return true;
        }
        focused=null; return false;
    }
    public boolean drag(double mx) {
        if (draggingSetting instanceof SliderSettings slider) setSlider(slider, mx);
        else if (draggingSetting instanceof ColorSetting color) color(color, mx, colorChannel);
        else return false;
        return true;
    }

    void clearHitboxes() {
        y = Float.NEGATIVE_INFINITY;
        positions.clear();
    }

    void release() {
        draggingSetting = null;
    }

    private void setSlider(SliderSettings v,double mx) {float f=(float)Math.clamp((mx-x-8)/(width-16),0,1);float value=v.getMin()+f*(v.getMax()-v.getMin());v.setValue(v.isInteger()?Math.round(value):Math.round(value*100f)/100f);}
    private void color(ColorSetting c,double mx,int i){float f=(float)Math.clamp((mx-x-50)/(width-62),0,1); switch(i){case 0->c.setHue(f);case 1->c.setSaturation(f);case 2->c.setBrightness(f);case 3->c.setAlpha(f);}}
    private static boolean inside(double mx,double my,float x,float y,float w,float h){return mx>=x&&mx<x+w&&my>=y&&my<y+h;}
}
