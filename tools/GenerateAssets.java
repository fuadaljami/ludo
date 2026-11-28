import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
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
 *  - Legacy API 24-25 launcher PNGs under `app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/` (`--icons`)
 *
 * Run from repository root:
 *   java tools/GenerateAssets.java
 */
public final class GenerateAssets {
    private static final int SAMPLE_RATE = 44_100;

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
        System.out.println("Generated 6 WAV assets in " + rawDir.toAbsolutePath());
    }

    private static void generateLauncherIcons(Path resDir) throws IOException {
        String[] densities = {"mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi", "mipmap-xxhdpi", "mipmap-xxxhdpi"};
        int[] sizes = {48, 72, 96, 144, 192};

        for (int i = 0; i < densities.length; i++) {
            Path dir = resDir.resolve(densities[i]);
            Files.createDirectories(dir);
            writeLauncherPng(dir.resolve("ic_launcher.png"), sizes[i], false);
            writeLauncherPng(dir.resolve("ic_launcher_round.png"), sizes[i], true);
        }
        System.out.println("Generated legacy launcher PNGs for mdpi..xxxhdpi in " + resDir.toAbsolutePath());
    }

    private static void writeLauncherPng(Path path, int size, boolean round) throws IOException {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        double s = size / 108.0;
        double pad = size * 0.04;
        double maskSize = size - pad * 2.0;
        Shape clip = round
            ? new Ellipse2D.Double(pad, pad, maskSize, maskSize)
            : new RoundRectangle2D.Double(pad, pad, maskSize, maskSize, size * 0.22, size * 0.22);

        g.setClip(clip);

        // Background
        g.setColor(new Color(0x0E, 0x7C, 0x8A));
        g.fillRect(0, 0, size, size);
        g.setColor(new Color(0x14, 0x98, 0xA6));
        g.fill(new Ellipse2D.Double((54 - 46) * s, (54 - 46) * s, 92 * s, 92 * s));

        // Mini board card inside safe zone (scaled slightly larger for legacy non-cropped look)
        double bx = 21 * s;
        double by = 21 * s;
        double bw = 66 * s;
        double br = 9 * s;
        g.setColor(new Color(0x07, 0x36, 0x3C, 72));
        g.fill(new RoundRectangle2D.Double(bx, by + 2.5 * s, bw, bw, br, br));

        g.setColor(new Color(0xFF, 0xFB, 0xF2));
        g.fill(new RoundRectangle2D.Double(bx, by, bw, bw, br, br));
        g.setColor(new Color(0x09, 0x4C, 0x54));
        g.setStroke(new BasicStroke((float) (2.2 * s)));
        g.draw(new RoundRectangle2D.Double(bx, by, bw, bw, br, br));

        // 4 corner yards
        double m = 24 * s;
        double yw = 21 * s;
        double gap = 18 * s;
        Color green = new Color(0x00, 0x9E, 0x73);
        Color gold = new Color(0xE6, 0x9F, 0x00);
        Color red = new Color(0xD5, 0x5E, 0x00);
        Color blue = new Color(0x00, 0x72, 0xB2);

        g.setColor(green);
        g.fill(new RoundRectangle2D.Double(m, m, yw, yw, 5 * s, 5 * s));
        g.setColor(gold);
        g.fill(new RoundRectangle2D.Double(m + yw + gap, m, yw, yw, 5 * s, 5 * s));
        g.setColor(red);
        g.fill(new RoundRectangle2D.Double(m, m + yw + gap, yw, yw, 5 * s, 5 * s));
        g.setColor(blue);
        g.fill(new RoundRectangle2D.Double(m + yw + gap, m + yw + gap, yw, yw, 5 * s, 5 * s));

        // Inner yard circles
        g.setColor(new Color(0xFF, 0xFB, 0xF2));
        double dotR = 5.2 * s;
        double[][] yardCenters = {
            {m + yw * 0.5, m + yw * 0.5},
            {m + yw + gap + yw * 0.5, m + yw * 0.5},
            {m + yw * 0.5, m + yw + gap + yw * 0.5},
            {m + yw + gap + yw * 0.5, m + yw + gap + yw * 0.5}
        };
        for (double[] yc : yardCenters) {
            g.fill(new Ellipse2D.Double(yc[0] - dotR, yc[1] - dotR, dotR * 2, dotR * 2));
        }

        // Home columns
        g.setColor(green);
        g.fillRect((int) Math.round(25 * s), (int) Math.round(50.5 * s), (int) Math.round(20 * s), (int) Math.round(7 * s));
        g.setColor(gold);
        g.fillRect((int) Math.round(50.5 * s), (int) Math.round(25 * s), (int) Math.round(7 * s), (int) Math.round(20 * s));
        g.setColor(blue);
        g.fillRect((int) Math.round(63 * s), (int) Math.round(50.5 * s), (int) Math.round(20 * s), (int) Math.round(7 * s));
        g.setColor(red);
        g.fillRect((int) Math.round(50.5 * s), (int) Math.round(63 * s), (int) Math.round(7 * s), (int) Math.round(20 * s));

        // Center finish triangles
        double c0 = 45 * s;
        double c1 = 63 * s;
        double mid = 54 * s;
        drawTri(g, green, c0, c0, mid, mid, c0, c1, s);
        drawTri(g, gold, c0, c0, c1, c0, mid, mid, s);
        drawTri(g, blue, c1, c0, c1, c1, mid, mid, s);
        drawTri(g, red, c0, c1, mid, mid, c1, c1, s);

        // Center white pawn head badge
        double cr = 5.2 * s;
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(mid - cr, mid - cr, cr * 2, cr * 2));
        g.setColor(new Color(0x14, 0x18, 0x1F));
        g.setStroke(new BasicStroke((float) (1.4 * s)));
        g.draw(new Ellipse2D.Double(mid - cr, mid - cr, cr * 2, cr * 2));

        g.dispose();
        ImageIO.write(img, "png", path.toFile());
    }

    private static void drawTri(
        Graphics2D g,
        Color fill,
        double x1, double y1,
        double x2, double y2,
        double x3, double y3,
        double s
    ) {
        Path2D p = new Path2D.Double();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        p.lineTo(x3, y3);
        p.closePath();
        g.setColor(fill);
        g.fill(p);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke((float) (1.2 * s)));
        g.draw(p);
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
