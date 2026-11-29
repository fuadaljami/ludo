import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Deterministic offline asset synthesizer for `:app`.
 *
 * Generates:
 *  - 44.1 kHz 16-bit mono PCM WAV sound effects under `app/src/main/res/raw/` (`--wav`)
 *  - Adaptive foreground PNGs (`ic_launcher_foreground.png`) and legacy API 24-25 launcher PNGs
 *    (`ic_launcher.png`, `ic_launcher_round.png`) from `art/app_icon_source.*` under
 *    `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/` (`--icons`)
 *
 * Run from repository root:
 *   java tools/GenerateAssets.java
 */
public final class GenerateAssets {
    private static final int SAMPLE_RATE = 44_100;

    // Fixed deterministic crop constants for art/app_icon_source.jpg (2048x2048).
    // Crops inside the outer white corners and dark rounded frame (border ends at 104..132 / 1944..1945)
    // and clips the rounded inner frame corners over seamless quadrant/track bleeds.
    private static final int ICON_CROP_LEFT = 148;
    private static final int ICON_CROP_TOP = 148;
    private static final int ICON_CROP_SIZE = 1752;

    // On the 108 dp adaptive foreground grid, placing the cropped 1752x1752 board inside [14..94] dp
    // (80 dp core) keeps the focal "LUDO", crown, and die strictly inside the 66 dp inner safe zone
    // ([21..87] dp), while extending past the 72 dp mask boundary to 108 dp seamlessly.
    private static final double ADAPTIVE_CORE_INSET_DP = 14.0;
    private static final double ADAPTIVE_GRID_DP = 108.0;

    public static void main(String[] args) throws IOException {
        boolean runWav = args.length == 0;
        boolean runIcons = args.length == 0;
        for (String arg : args) {
            if ("--wav".equals(arg)) runWav = true;
            if ("--icons".equals(arg)) runIcons = true;
        }
        if (runWav) {
            generateWavs(Paths.get("app", "src", "main", "res", "raw"));
        }
        if (runIcons) {
            generateLauncherIcons(Paths.get("app", "src", "main", "res"));
        }
    }

    private static void generateWavs(Path rawDir) throws IOException {
        Files.createDirectories(rawDir);
        Files.deleteIfExists(rawDir.resolve("bonus_roll.wav"));
        writeWav(rawDir.resolve("dice_rattle.wav"), synthDiceRattle());
        writeWav(rawDir.resolve("dice_six.wav"), synthDiceSix());
        writeWav(rawDir.resolve("token_hop.wav"), synthTokenHop());
        writeWav(rawDir.resolve("capture.wav"), synthCapture());
        writeWav(rawDir.resolve("pawn_home.wav"), synthPawnHome());
        writeWav(rawDir.resolve("victory.wav"), synthVictory());
        writeWav(rawDir.resolve("ui_click.wav"), synthUiClick());
        System.out.println("Generated 7 WAV assets in " + rawDir.toAbsolutePath());
    }

    private static void generateLauncherIcons(Path resDir) throws IOException {
        BufferedImage source = loadIconSource();
        BufferedImage croppedBoard = cropAndBleedBoard(source);

        String[] densities = {"mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi", "mipmap-xxhdpi", "mipmap-xxxhdpi"};
        int[] legacySizes = {48, 72, 96, 144, 192};
        int[] adaptiveForegroundSizes = {108, 162, 216, 324, 432};

        for (int i = 0; i < densities.length; i++) {
            Path dir = resDir.resolve(densities[i]);
            Files.createDirectories(dir);
            writeAdaptiveForegroundPng(dir.resolve("ic_launcher_foreground.png"), croppedBoard, adaptiveForegroundSizes[i]);
            writeLegacyLauncherPng(dir.resolve("ic_launcher.png"), croppedBoard, legacySizes[i], false);
            writeLegacyLauncherPng(dir.resolve("ic_launcher_round.png"), croppedBoard, legacySizes[i], true);
        }
        System.out.println("Generated adaptive foreground + legacy launcher PNGs for mdpi..xxxhdpi in " + resDir.toAbsolutePath());
    }

    private static BufferedImage loadIconSource() throws IOException {
        String[] candidates = {"art/app_icon_source.jpg", "art/app_icon_source.jpeg", "art/app_icon_source.png"};
        for (String rel : candidates) {
            Path p = Paths.get(rel);
            if (Files.isRegularFile(p)) {
                BufferedImage loaded = ImageIO.read(p.toFile());
                if (loaded != null) {
                    return loaded;
                }
            }
        }
        throw new IOException("Missing art/app_icon_source.{jpg,jpeg,png}");
    }

    /**
     * Crops strictly inside [ICON_CROP_LEFT, ICON_CROP_TOP, ICON_CROP_SIZE] and builds a
     * full-bleed square canvas where outer border pixels extend seamlessly past 72 dp to 108 dp.
     */
    private static BufferedImage cropAndBleedBoard(BufferedImage source) {
        int x0 = Math.max(0, Math.min(source.getWidth() - ICON_CROP_SIZE, ICON_CROP_LEFT));
        int y0 = Math.max(0, Math.min(source.getHeight() - ICON_CROP_SIZE, ICON_CROP_TOP));
        BufferedImage core = source.getSubimage(x0, y0, ICON_CROP_SIZE, ICON_CROP_SIZE);

        double coreFrac = (ADAPTIVE_GRID_DP - 2.0 * ADAPTIVE_CORE_INSET_DP) / ADAPTIVE_GRID_DP;
        int fullSize = (int) Math.round(ICON_CROP_SIZE / coreFrac);
        int pad = (fullSize - ICON_CROP_SIZE) / 2;

        BufferedImage fullBleed = new BufferedImage(fullSize, fullSize, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = fullBleed.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        // Edge-clamp extend the 4 corner & 4 side strips from clean border-free samples
        int s = ICON_CROP_SIZE;
        // Fill 4 quadrant background colors seamlessly from clean interior yard samples
        Color tlColor = new Color(core.getRGB((int) (s * 0.14), (int) (s * 0.14)));
        Color trColor = new Color(core.getRGB((int) (s * 0.86), (int) (s * 0.14)));
        Color blColor = new Color(core.getRGB((int) (s * 0.14), (int) (s * 0.86)));
        Color brColor = new Color(core.getRGB((int) (s * 0.86), (int) (s * 0.86)));
        int half = fullSize / 2;
        g.setColor(tlColor);
        g.fillRect(0, 0, half, half);
        g.setColor(trColor);
        g.fillRect(half, 0, fullSize - half, half);
        g.setColor(blColor);
        g.fillRect(0, half, half, fullSize - half);
        g.setColor(brColor);
        g.fillRect(half, half, fullSize - half, fullSize - half);

        // Extend only the central track strips (38%..62%) outward so curved dark corners are never smeared
        int t0 = (int) Math.round(s * 0.38);
        int t1 = (int) Math.round(s * 0.62);
        g.drawImage(core, pad + t0, 0, pad + t1, pad, t0, 2, t1, 3, null);
        g.drawImage(core, pad + t0, pad + s, pad + t1, fullSize, t0, s - 3, t1, s - 2, null);
        g.drawImage(core, 0, pad + t0, pad, pad + t1, 2, t0, 3, t1, null);
        g.drawImage(core, pad + s, pad + t0, fullSize, pad + t1, s - 3, t0, s - 2, t1, null);

        // Clip out the rounded dark frame corners of core so zero dark corner arcs remain
        Shape oldClip = g.getClip();
        double cornerArc = s * 0.23;
        g.setClip(new RoundRectangle2D.Double(pad, pad, s, s, cornerArc, cornerArc));
        g.drawImage(core, pad, pad, pad + s, pad + s, 0, 0, s, s, null);
        g.setClip(oldClip);
        g.dispose();
        return fullBleed;
    }

    private static void writeAdaptiveForegroundPng(Path path, BufferedImage fullBleed, int size) throws IOException {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(fullBleed, 0, 0, size, size, null);
        g.dispose();
        ImageIO.write(out, "png", path.toFile());
    }

    private static void writeLegacyLauncherPng(Path path, BufferedImage fullBleed, int size, boolean round) throws IOException {
        // Sample the central 78% of the full-bleed canvas so legacy icons fill their mask richly
        int margin = (int) Math.round(fullBleed.getWidth() * 0.11);
        int span = fullBleed.getWidth() - margin * 2;

        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        double pad = size * 0.04;
        double maskSize = size - pad * 2.0;
        Shape maskShape = round
            ? new Ellipse2D.Double(pad, pad, maskSize, maskSize)
            : new RoundRectangle2D.Double(pad, pad, maskSize, maskSize, size * 0.22, size * 0.22);

        // Render anti-aliased alpha mask first, then composite the artwork with SrcIn for crisp edges
        g.setColor(Color.WHITE);
        g.fill(maskShape);
        g.setComposite(AlphaComposite.SrcIn);
        g.drawImage(fullBleed, 0, 0, size, size, margin, margin, margin + span, margin + span, null);

        // Subtle crisp dark outer rim inside mask
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(new Color(0x0D, 0x15, 0x28, 190));
        g.setStroke(new BasicStroke(Math.max(1.2f, size * 0.025f)));
        g.draw(maskShape);

        g.dispose();
        ImageIO.write(img, "png", path.toFile());
    }

    private static double[] synthDiceRattle() {
        double durationSec = 0.34;
        int n = (int) (SAMPLE_RATE * durationSec);
        double[] buf = new double[n];
        Random rng = new Random(0x51A7E02L);
        // Staggered wooden cup / tabletop clacks with warm wood resonance
        double[] burstTimes = {0.008, 0.048, 0.095, 0.145, 0.198, 0.248, 0.292};
        double[] burstFreqs = {720.0, 940.0, 810.0, 1020.0, 860.0, 960.0, 740.0};
        double[] burstGains = {0.62, 0.80, 0.72, 0.90, 0.78, 0.68, 0.54};

        for (int b = 0; b < burstTimes.length; b++) {
            int start = (int) (burstTimes[b] * SAMPLE_RATE);
            int len = (int) (0.042 * SAMPLE_RATE);
            double f = burstFreqs[b];
            double woodF = 240.0 + (b % 3) * 45.0;
            double gain = burstGains[b];
            double prevNoise = 0.0;
            for (int i = 0; i < len && start + i < n; i++) {
                double t = i / (double) SAMPLE_RATE;
                double attack = Math.min(1.0, t / 0.0018);
                double decay = Math.exp(-t * 95.0);
                double woodBody = Math.sin(2.0 * Math.PI * woodF * t) * Math.exp(-t * 65.0) * 0.48;
                double clack = Math.sin(2.0 * Math.PI * f * t) * 0.42
                    + Math.sin(2.0 * Math.PI * (f * 1.56) * t) * 0.18;
                double rawNoise = rng.nextDouble() * 2.0 - 1.0;
                double lpNoise = 0.55 * prevNoise + 0.45 * rawNoise;
                prevNoise = lpNoise;
                double grit = lpNoise * Math.exp(-t * 260.0) * 0.30;
                buf[start + i] += (woodBody + clack * decay + grit) * attack * gain;
            }
        }
        applyFadeOut(buf, 0.025);
        return normalize(buf, 0.85);
    }

    private static double[] synthDiceSix() {
        // Bright ascending shimmer chime on rolling a 6
        double durationSec = 0.30;
        int n = (int) (SAMPLE_RATE * durationSec);
        double[] buf = new double[n];
        double[] noteStarts = {0.0, 0.055, 0.115};
        double[] noteFreqs = {783.99, 987.77, 1567.98}; // G5 -> B5 -> G6
        double[] noteDurs = {0.14, 0.15, 0.18};
        for (int k = 0; k < noteStarts.length; k++) {
            addWarmBellNote(buf, noteStarts[k], noteDurs[k], noteFreqs[k], 0.72);
        }
        applyFadeOut(buf, 0.030);
        return normalize(buf, 0.84);
    }

    private static double[] synthTokenHop() {
        // Crisp tactile wooden/resin pawn tap
        double durationSec = 0.085;
        int n = (int) (SAMPLE_RATE * durationSec);
        double[] buf = new double[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double progress = i / (double) n;
            double freq = 580.0 + 180.0 * progress;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double attack = Math.min(1.0, t / 0.0022);
            double tapBody = Math.sin(2.0 * Math.PI * 265.0 * t) * Math.exp(-t * 85.0) * 0.45;
            double knock = (Math.sin(phase) * 0.72 + Math.sin(phase * 2.0) * 0.16) * Math.exp(-t * 58.0);
            buf[i] = (tapBody + knock) * attack;
        }
        applyFadeOut(buf, 0.012);
        return normalize(buf, 0.82);
    }

    private static double[] synthCapture() {
        // Punchy descending "eaten/captured" thud
        double durationSec = 0.26;
        int n = (int) (SAMPLE_RATE * durationSec);
        double[] buf = new double[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double freq = 620.0 * Math.exp(-t * 6.5) + 115.0;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double attack = Math.min(1.0, t / 0.0025);
            double decay = Math.exp(-t * 13.5);
            double swoop = (Math.sin(phase) * 0.65 + Math.sin(phase * 0.5) * 0.35) * decay;
            double subThud = Math.sin(2.0 * Math.PI * 98.0 * t) * Math.exp(-t * 24.0) * 0.55;
            buf[i] = (swoop + subThud) * attack;
        }
        applyFadeOut(buf, 0.025);
        return normalize(buf, 0.88);
    }

    private static double[] synthPawnHome() {
        // Celebratory warm chime chord when a pawn reaches home
        double durationSec = 0.38;
        int n = (int) (SAMPLE_RATE * durationSec);
        double[] buf = new double[n];
        double[] noteStarts = {0.0, 0.055, 0.110, 0.170};
        double[] noteFreqs = {523.25, 659.25, 783.99, 1046.50}; // C5 E5 G5 C6
        double[] noteDurs = {0.26, 0.26, 0.24, 0.21};
        for (int k = 0; k < noteStarts.length; k++) {
            addWarmBellNote(buf, noteStarts[k], noteDurs[k], noteFreqs[k], 0.65);
        }
        applyFadeOut(buf, 0.040);
        return normalize(buf, 0.84);
    }

    private static double[] synthUiClick() {
        // Short, warm, subtle wooden tap/pop (~40 ms) at gentle volume so rapid menu taps feel crisp
        double durationSec = 0.040;
        int n = (int) (SAMPLE_RATE * durationSec);
        double[] buf = new double[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SAMPLE_RATE;
            double progress = i / (double) n;
            double freq = 660.0 - 160.0 * progress;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double attack = Math.min(1.0, t / 0.0018);
            double woodBody = Math.sin(2.0 * Math.PI * 290.0 * t) * Math.exp(-t * 145.0) * 0.58;
            double pop = (Math.sin(phase) * 0.65 + Math.sin(phase * 2.0) * 0.14) * Math.exp(-t * 110.0);
            buf[i] = (woodBody + pop) * attack;
        }
        applyFadeOut(buf, 0.008);
        return normalize(buf, 0.36);
    }

    private static double[] synthVictory() {
        // Short, upbeat win fanfare
        double durationSec = 0.82;
        int n = (int) (SAMPLE_RATE * durationSec);
        double[] buf = new double[n];
        double[] noteStarts = {0.0, 0.095, 0.190, 0.295, 0.420, 0.420, 0.420};
        double[] noteFreqs = {523.25, 659.25, 783.99, 1046.50, 1046.50, 1318.51, 1567.98};
        double[] noteDurs = {0.22, 0.22, 0.24, 0.24, 0.40, 0.40, 0.40};
        double[] noteAmps = {0.65, 0.68, 0.72, 0.78, 0.55, 0.48, 0.42};
        for (int k = 0; k < noteStarts.length; k++) {
            addWarmBellNote(buf, noteStarts[k], noteDurs[k], noteFreqs[k], noteAmps[k]);
        }
        applyFadeOut(buf, 0.065);
        return normalize(buf, 0.86);
    }

    private static void addWarmBellNote(double[] buf, double startSec, double durSec, double freq, double amp) {
        int start = (int) (startSec * SAMPLE_RATE);
        int len = (int) (durSec * SAMPLE_RATE);
        for (int i = 0; i < len && start + i < buf.length; i++) {
            double t = i / (double) SAMPLE_RATE;
            double attack = Math.min(1.0, t / 0.006);
            double decay = Math.exp(-t * 8.5);
            double val = Math.sin(2.0 * Math.PI * freq * t) * 0.72
                + Math.sin(2.0 * Math.PI * (freq * 2.0) * t) * 0.20 * Math.exp(-t * 14.0)
                + Math.sin(2.0 * Math.PI * (freq * 0.5) * t) * 0.08 * Math.exp(-t * 10.0);
            buf[start + i] += val * attack * decay * amp;
        }
    }

    private static void applyFadeOut(double[] buf, double fadeSec) {
        int fadeSamples = Math.min(buf.length, (int) (fadeSec * SAMPLE_RATE));
        int start = buf.length - fadeSamples;
        for (int i = 0; i < fadeSamples; i++) {
            double scale = 1.0 - (i / (double) fadeSamples);
            buf[start + i] *= scale;
        }
    }

    private static double[] normalize(double[] buf, double targetPeak) {
        double maxAbs = 1e-9;
        for (double v : buf) {
            double a = Math.abs(v);
            if (a > maxAbs) maxAbs = a;
        }
        double scale = targetPeak / maxAbs;
        double[] out = new double[buf.length];
        for (int i = 0; i < buf.length; i++) {
            out[i] = Math.max(-1.0, Math.min(1.0, buf[i] * scale));
        }
        return out;
    }

    private static void writeWav(Path path, double[] samples) throws IOException {
        int dataBytes = samples.length * 2;
        ByteArrayOutputStream baos = new ByteArrayOutputStream(44 + dataBytes);
        ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        header.put(new byte[] {'R', 'I', 'F', 'F'});
        header.putInt(36 + dataBytes);
        header.put(new byte[] {'W', 'A', 'V', 'E'});
        header.put(new byte[] {'f', 'm', 't', ' '});
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) 1);
        header.putInt(SAMPLE_RATE);
        header.putInt(SAMPLE_RATE * 2);
        header.putShort((short) 2);
        header.putShort((short) 16);
        header.put(new byte[] {'d', 'a', 't', 'a'});
        header.putInt(dataBytes);
        baos.write(header.array());

        ByteBuffer pcm = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN);
        for (double s : samples) {
            short val = (short) Math.round(s * 32767.0);
            pcm.putShort(val);
        }
        baos.write(pcm.array());
        Files.write(path, baos.toByteArray());
    }
}
