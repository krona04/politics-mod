package net.krona.politicsmod.ideology;

import java.util.List;

/**
 * The political test: twenty statements, five for each axis. An answer is 0 (strongly disagree) to 4 (strongly agree);
 * agreeing moves the axis toward the pole the statement stands for.
 */
public final class IdeologyTest {

    /** @param direction +1 when agreeing means the positive pole of the axis, −1 the negative one */
    public record Statement(String key, Axis axis, int direction) {
    }

    public static final List<Statement> STATEMENTS = List.of(
            s(1, Axis.ECONOMY, -1), s(2, Axis.DIPLOMACY, -1), s(3, Axis.STATE, -1), s(4, Axis.SOCIETY, -1),
            s(5, Axis.ECONOMY, 1), s(6, Axis.DIPLOMACY, 1), s(7, Axis.STATE, 1), s(8, Axis.SOCIETY, 1),
            s(9, Axis.ECONOMY, -1), s(10, Axis.DIPLOMACY, -1), s(11, Axis.STATE, 1), s(12, Axis.SOCIETY, 1),
            s(13, Axis.ECONOMY, 1), s(14, Axis.DIPLOMACY, 1), s(15, Axis.STATE, -1), s(16, Axis.SOCIETY, -1),
            s(17, Axis.ECONOMY, -1), s(18, Axis.DIPLOMACY, 1), s(19, Axis.STATE, 1), s(20, Axis.SOCIETY, -1));

    public static final int ANSWERS = 5;

    private IdeologyTest() {
    }

    private static Statement s(int n, Axis axis, int direction) {
        return new Statement("ideology.politicsmod.test." + n, axis, direction);
    }

    /** The position a set of answers gives, or null when the answers are malformed. */
    public static float[] score(String answers) {
        if (answers == null || answers.length() != STATEMENTS.size()) return null;
        float[] sum = Views.zero();
        int[] count = new int[Axis.COUNT];
        for (int i = 0; i < STATEMENTS.size(); i++) {
            int a = answers.charAt(i) - '0';
            if (a < 0 || a >= ANSWERS) return null;
            Statement st = STATEMENTS.get(i);
            sum[st.axis().ordinal()] += (a - 2) * st.direction();
            count[st.axis().ordinal()]++;
        }
        for (int i = 0; i < Axis.COUNT; i++) sum[i] = count[i] == 0 ? 0 : Views.clamp(sum[i] * 100f / (2 * count[i]));
        return sum;
    }
}
