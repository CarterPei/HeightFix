import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * 生成 KuayueHeightFix 模组图标（512x512 PNG）。
 *
 * <p>与 HeightFix 的图标同构但方向相反：左侧钢轨高、右侧低，蓝色向下的箭头，
 * 表示「把 Hexie 列车压低到 Kuayue 钢轨高度」。纯 Java2D 绘制，无第三方素材、无水印。</p>
 */
public final class MakeIcon2 {

    private static final int S = 512;

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        RoundRectangle2D bg = new RoundRectangle2D.Double(0, 0, S, S, 112, 112);
        g.setPaint(new GradientPaint(0, 0, new Color(0x1E, 0x2C, 0x38),
                0, S, new Color(0x0B, 0x12, 0x19)));
        g.fill(bg);
        g.setClip(bg);

        // 背景网格
        g.setColor(new Color(255, 255, 255, 14));
        g.setStroke(new BasicStroke(1f));
        for (int x = 64; x < S; x += 64) {
            g.drawLine(x, 0, x, S);
        }
        for (int y = 64; y < S; y += 64) {
            g.drawLine(0, y, S, y);
        }

        // 轨道参数：左侧高、右侧低（与 HeightFix 图标相反）
        int leftTop = 268;
        int rightTop = 336;
        int stepX = 256;
        int leftX0 = 56, leftX1 = stepX;
        int rightX0 = stepX, rightX1 = 456;

        // 台阶（竖直连接段）
        g.setColor(new Color(0x54, 0x63, 0x72));
        g.fill(new Rectangle2D.Double(stepX - 14, leftTop, 28, rightTop - leftTop + 14));
        g.setColor(new Color(0x86, 0x96, 0xA6));
        g.fill(new Rectangle2D.Double(stepX - 14, leftTop, 8, rightTop - leftTop + 14));

        drawRail(g, leftX0, leftX1, leftTop);
        drawRail(g, rightX0, rightX1, rightTop);

        // 箭头：从上方指向下方，示意「压低」
        int ax = 300, ay = 118;
        g.setColor(new Color(0x4F, 0xA3, 0xFF));
        Path2D arrow = new Path2D.Double();
        arrow.moveTo(ax, ay + 116);          // 尖端
        arrow.lineTo(ax - 34, ay + 70);
        arrow.lineTo(ax - 14, ay + 70);
        arrow.lineTo(ax - 14, ay);           // 柱身
        arrow.lineTo(ax + 14, ay);
        arrow.lineTo(ax + 14, ay + 70);
        arrow.lineTo(ax + 34, ay + 70);
        arrow.closePath();
        g.fill(arrow);
        g.setColor(new Color(0x9C, 0xCB, 0xFF));
        g.fill(new Rectangle2D.Double(ax - 6, ay + 10, 10, 56));

        g.setClip(null);
        g.dispose();

        File out = new File(args.length > 0 ? args[0] : "icon.png");
        ImageIO.write(img, "PNG", out);
        System.out.println("written " + out.getAbsolutePath() + " " + out.length() + " bytes");
    }

    /** 一段轨道：轨枕 + 轨腰 + 亮色轨面。 */
    private static void drawRail(Graphics2D g, int x0, int x1, int top) {
        int sleeperW = 34;
        int gap = 58;
        for (int x = x0 + 6; x + sleeperW <= x1 - 4; x += gap) {
            g.setColor(new Color(0x45, 0x51, 0x5E));
            g.fill(new Rectangle2D.Double(x, top + 26, sleeperW, 46));
            g.setColor(new Color(0x59, 0x67, 0x76));
            g.fill(new Rectangle2D.Double(x, top + 26, sleeperW, 10));
        }
        g.setColor(new Color(0x70, 0x7F, 0x8F));
        g.fill(new Rectangle2D.Double(x0, top, x1 - x0, 30));
        g.setColor(new Color(0xD3, 0xDC, 0xE6));
        g.fill(new Rectangle2D.Double(x0, top, x1 - x0, 12));
        g.setColor(new Color(255, 255, 255, 90));
        g.fill(new Rectangle2D.Double(x0, top, x1 - x0, 4));
    }

    private MakeIcon2() {
    }
}
