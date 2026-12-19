package dev.sotkai.island;

import android.graphics.Color;

import static dev.sotkai.island.Prefs.*;

final class Look {
    static final class Theme {
        final String name;
        final int base, accent;
        Theme(String name, int base, int accent) {
            this.name = name;
            this.base = base;
            this.accent = accent;
        }
    }

    static final Theme[] THEMES = {
            new Theme("Классика", 0xff020204, 0xfff9fafc),
            new Theme("Лайм", 0xff0d1109, 0xffb9f468),
            new Theme("Коралл", 0xff170b0e, 0xffff746b),
            new Theme("Мята", 0xff08221d, 0xff79f0bf),
            new Theme("Лаванда", 0xff1d162d, 0xffc4a4ff),
            new Theme("Лёд", 0xff071b32, 0xff8bceff),
            new Theme("Светлая", 0xfff5f4f1, 0xff171821),
            new Theme("Сакура", 0xff25111e, 0xffff98c6),
            new Theme("Янтарь", 0xff1d160c, 0xffffc751),
            new Theme("Алый", 0xff090304, 0xffff5156),
            new Theme("Индиго", 0xff101337, 0xffb3baff),
            new Theme("Хвоя", 0xff092420, 0xffffe2ab)
    };

    static final int[] SWATCHES = {0xfffcfcff, 0xffb9f468, 0xffff6e62, 0xffffac4f, 0xffffdc62,
            0xff70eeb8, 0xff58cbff, 0xffb09bff, 0xffff8acc, 0xff111217};

    final int base, ink, sub, card, accent, onAccent, stroke, effect, font;
    final float scale, radius, opacity;
    final boolean photo, shadow, border, animate;
    final int duration, motion;

    Look(Prefs p) {
        Theme theme = THEMES[clamp(p.number(THEME, 0), 0, THEMES.length - 1)];
        photo = p.has(PHOTO);
        base = photo ? 0xff06060b : p.number(BASE, theme.base);
        ink = Color.luminance(base) > .29 ? 0xff14141c : 0xfff9f9fc;
        sub = blend(base, ink, .68f);
        card = blend(base, ink, .085f);
        stroke = blend(base, ink, .17f);
        int chosen = p.number(ACCENT, theme.accent);
        accent = contrast(base, chosen) >= 3.2 ? chosen : ink;
        onAccent = Color.luminance(accent) > .3 ? 0xff0a0b0e : 0xffffffff;
        effect = p.number(VISUAL, 0);
        font = p.number(FONT, 0);
        scale = clamp(p.number(SCALE, 100), 80, 135) / 100f;
        radius = clamp(p.number(RADIUS, 26), 4, 40);
        opacity = clamp(p.number(OPACITY, 100), 68, 100) / 100f;
        shadow = p.has(SHADOW);
        border = p.has(BORDER);
        motion = clamp(p.number(MOTION, 1), 0, 3);
        animate = motion != 3 && !p.has(ECONOMY) && android.animation.ValueAnimator.areAnimatorsEnabled();
        duration = !animate ? 0 : switch (p.number(SPEED, 1)) {
            case 0 -> 160;
            case 2 -> 430;
            default -> 270;
        };
    }

    static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    static int alpha(int color, int opacity) {
        return (color & 0x00ffffff) | (clamp(opacity, 0, 255) << 24);
    }

    static int blend(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
                Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }

    private static double contrast(int a, int b) {
        double x = Color.luminance(a), y = Color.luminance(b);
        return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
    }
}
