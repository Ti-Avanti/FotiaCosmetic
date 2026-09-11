package gg.fotia.cosmetic.gui.config;

import java.util.ArrayList;
import java.util.List;

public final class MenuLayout {
    private static final int ROW_WIDTH = 9;

    private final List<String> rows;

    private MenuLayout(List<String> rows) {
        this.rows = rows;
    }

    public static MenuLayout parse(List<String> configuredRows) {
        if (configuredRows == null || configuredRows.isEmpty() || configuredRows.size() > 6) {
            throw new IllegalArgumentException("layout 必须包含 1 到 6 行");
        }
        ArrayList<String> validated = new ArrayList<>(configuredRows.size());
        for (int row = 0; row < configuredRows.size(); row++) {
            String value = configuredRows.get(row);
            if (value == null || value.length() != ROW_WIDTH) {
                throw new IllegalArgumentException("layout 第 " + (row + 1) + " 行必须正好包含 9 个字符");
            }
            validated.add(value);
        }
        return new MenuLayout(List.copyOf(validated));
    }

    public List<Integer> slots(char role) {
        ArrayList<Integer> slots = new ArrayList<>();
        for (int row = 0; row < rows.size(); row++) {
            String value = rows.get(row);
            for (int column = 0; column < ROW_WIDTH; column++) {
                if (value.charAt(column) == role) {
                    slots.add(row * ROW_WIDTH + column);
                }
            }
        }
        return List.copyOf(slots);
    }

    public int rows() {
        return rows.size();
    }

    public int size() {
        return rows.size() * ROW_WIDTH;
    }
}
