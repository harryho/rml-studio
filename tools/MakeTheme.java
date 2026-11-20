import de.muntjak.tinylookandfeel.Theme;
import de.muntjak.tinylookandfeel.controlpanel.ColorReference;
import java.awt.Color;
import java.io.File;
import java.lang.reflect.Field;

/**
 * RML Studio theme generator: loads a TinyLaF theme file, rotates every color's hue
 * to the RML indigo family (228°) while keeping each shade's saturation/lightness,
 * and saves the result. Run: java -cp <tinylaf.jar>:tools MakeTheme <in.theme> <out.theme>
 */
public class MakeTheme {
    static final float TARGET_HUE = 228f / 360f; // RML indigo

    public static void main(String[] args) throws Exception {
        File in = new File(args[0]), out = new File(args[1]);
        int[] ids = {Theme.TINY_STYLE, Theme.YQ_STYLE, Theme.CUSTOM_STYLE, Theme.W99_STYLE};
        boolean loaded = false;
        for (int id : ids) {
            if (Theme.loadTheme(in, id)) { loaded = true; System.out.println("loaded style " + id); break; }
        }
        if (!loaded) { System.out.println("LOAD FAILED"); System.exit(2); }

        String[] families = {"mainColor", "disColor", "backColor", "frameColor",
                             "sub1Color", "sub2Color", "sub3Color", "sub4Color", "sub5Color"};
        int changed = 0;
        for (String fam : families) {
            Field f = Theme.class.getField(fam);
            ColorReference[] arr = (ColorReference[]) f.get(null);
            if (arr == null) continue;
            for (int i = 0; i < arr.length; i++) {
                if (arr[i] == null) continue;
                Color c = arr[i].getColor();
                if (c == null) continue;
                float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
                // grayscale (near-zero saturation) stays grayscale; everything
                // else moves to the indigo hue, keeping brightness and strength
                if (hsb[1] > 0.08f) {
                    Color n = Color.getHSBColor(TARGET_HUE,
                            Math.max(0.10f, Math.min(hsb[1], 0.45f)), hsb[2]);
                    arr[i].setColor(n);
                    changed++;
                }
            }
        }
        Theme.saveTheme(out);
        System.out.println("recolored " + changed + " references -> " + out.getPath());
    }
}
