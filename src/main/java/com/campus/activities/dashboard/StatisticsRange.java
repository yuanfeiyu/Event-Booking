package com.campus.activities.dashboard;

import java.time.LocalDate;

record StatisticsRange(LocalDate start, LocalDate end) {
    private static final LocalDate FIRST = LocalDate.of(1000, 1, 1);
    private static final LocalDate LAST = LocalDate.of(9999, 12, 31);

    enum Option {
        WEEK("近 7 天"), THIRTY("近 30 天"), MONTH("本月"), ALL("全部时间"), CUSTOM("自定义");
        private final String label;

        Option(String label) {
            this.label = label;
        }

        public String label() { return label; }
    }

    static StatisticsRange all() {
        return new StatisticsRange(FIRST, LAST);
    }

    static StatisticsRange select(Option option, LocalDate today, LocalDate from, LocalDate to) {
        return switch (option) {
            case WEEK -> new StatisticsRange(today.minusDays(6), today);
            case THIRTY -> new StatisticsRange(today.minusDays(29), today);
            case MONTH -> new StatisticsRange(today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()));
            case ALL -> all();
            case CUSTOM -> new StatisticsRange(from, to);
        };
    }

    boolean valid() {
        return start != null && end != null && !start.isBefore(FIRST) && !end.isAfter(LAST) && !start.isAfter(end);
    }
}
