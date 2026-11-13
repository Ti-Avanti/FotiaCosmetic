package gg.fotia.cosmetic.gui.preview;

import gg.fotia.futureui.api.RasterImage;
import java.awt.image.BufferedImage;

/** 舞台只参与衣橱大预览；透明模型以最近邻叠加，不改变缩略图或模型坐标。 */
final class PreviewStage {
    private PreviewStage() { }
    static RasterImage compose(BufferedImage background, RasterImage model, int width, int height) {
        int[] pixels = new int[width * height];
        int left = (width - model.width()) / 2, top = height - model.height() - 9;
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int color = background.getRGB(x * background.getWidth() / width, y * background.getHeight() / height);
            if (x >= left && x < left + model.width() && y >= top && y < top + model.height()) {
                int foreground = model.pixel(x - left, y - top);
                if ((foreground >>> 24) >= 128) color = foreground;
            }
            pixels[y * width + x] = color;
        }
        return new RasterImage(width, height, pixels);
    }
}
