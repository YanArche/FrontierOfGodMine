package ww;

import java.util.List;

public record HatShape(int width, int height, int depth, double bottom, int color) {
    public static List<HatShape> forItem(String id) {
        return switch(id) {
            case "hood" -> List.of(
                new HatShape(10, 3, 10, .5, 0x82B6DD),
                new HatShape(8, 2, 8, -2.5, 0xAED7F1));
            case "mushroom" -> List.of(
                new HatShape(13, 2, 13, 0, 0xD96E7E),
                new HatShape(10, 2, 10, -2, 0xEF8B86),
                new HatShape(6, 1, 6, -4, 0xFFB490));
            case "top_hat" -> List.of(
                new HatShape(12, 1, 12, 0, 0x292336),
                new HatShape(8, 1, 8, -1, 0x9D4249),
                new HatShape(8, 5, 8, -2, 0x31283F));
            default -> List.of();
        };
    }
}
