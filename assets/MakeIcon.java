import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * 生成 HeightFix 模组图标（512x512 PNG）。
 * 纯 Java2D 绘制：深色圆角底 + 两段不等高的钢轨 + 台阶 + 橙色向上箭头。
 */
public final class MakeIcon {

    private static final int S = 512;

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // 背景：深色圆角 + 竖向渐变
        RoundRectangle2D bg = new RoundRectangle2D.Double(0, 0, S, S, 112, 112);
        g.setPaint(new GradientPaint(0, 0, new Color(0x23, 0x2E, 0x3C),
                0, S, new Color(0x0E, 0x14, 0x1C)));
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

        // 轨道参数：左侧低、右侧高
        int leftTop = 336;
        int rightTop = 268;
        int stepX = 256;
        int leftX0 = 56, leftX1 = stepX;
        int rightX0 = stepX, rightX1 = 456;

        // 台阶（竖直连接段）
        g.setColor(new Color(0x5A, 0x68, 0x77));
        g.fill(new Rectangle2D.Double(stepX - 14, rightTop, 28, leftTop - rightTop + 14));
        g.setColor(new Color(0x8D, 0x9B, 0xAA));
        g.fill(new Rectangle2D.Double(stepX - 14, rightTop, 8, leftTop - rightTop + 14));

        // 两段钢轨（轨面 + 轨腰）
        drawRail(g, leftX0, leftX1, leftTop);
        drawRail(g, rightX0, rightX1, rightTop);

        // 箭头：从台阶上方指向右上，示意「抬高」
        int ax = 300, ay = 150;
        g.setColor(new Color(0xFF, 0x9E, 0x3D));
        Path2D arrow = new Path2D.Double();
        arrow.moveTo(ax, ay);
        arrow.lineTo(ax + 34, ay + 46);
        arrow.lineTo(ax + 14, ay + 46);
        arrow.lineTo(ax + 14, ay + 116);
        arrow.lineTo(ax - 14, ay + 116);
        arrow.lineTo(ax - 14, ay + 46);
        arrow.lineTo(ax - 34, ay + 46);
        arrow.closePath();
        g.fill(arrow);
        g.setColor(new Color(0xFF, 0xC2, 0x7A));
        g.fill(new Rectangle2D.Double(ax - 6, ay + 52, 10, 56));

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
        // 轨枕（下方）
        for (int x = x0 + 6; x + sleeperW <= x1 - 4; x += gap) {
            g.setColor(new Color(0x4A, 0x55, 0x62));
            g.fill(new Rectangle2D.Double(x, top + 26, sleeperW, 46));
            g.setColor(new Color(0x5E, 0x6B, 0x79));
            g.fill(new Rectangle2D.Double(x, top + 26, sleeperW, 10));
        }
        // 轨腰
        g.setColor(new Color(0x74, 0x82, 0x91));
        g.fill(new Rectangle2D.Double(x0, top, x1 - x0, 30));
        // 轨面（亮）
        g.setColor(new Color(0xD3, 0xDC, 0xE6));
        g.fill(new Rectangle2D.Double(x0, top, x1 - x0, 12));
        // 高光
        g.setColor(new Color(255, 255, 255, 90));
        g.fill(new Rectangle2D.Double(x0, top, x1 - x0, 4));
    }

    private MakeIcon() {
    }
}
