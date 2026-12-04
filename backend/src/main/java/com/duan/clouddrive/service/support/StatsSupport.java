package com.duan.clouddrive.service.support;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 数据可视化聚合的通用取值与格式工具：MyBatis 聚合查询返回 Map，JDBC 类型在不同驱动下
 * 可能是 Number/Date/Timestamp/LocalDate，这里统一收敛，避免各 Service 重复判空与强转。
 */
public final class StatsSupport {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private StatsSupport() {
    }

    public static long asLong(Object value) {
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    public static int asInt(Object value) {
        return (int) asLong(value);
    }

    public static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    public static LocalDate asLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof Date date) {
            return date.toLocalDate();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.util.Date date) {
            return date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        }
        String text = String.valueOf(value);
        return LocalDate.parse(text.length() > 10 ? text.substring(0, 10) : text);
    }

    public static LocalDateTime asLocalDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof Date date) {
            return date.toLocalDate().atStartOfDay();
        }
        if (value instanceof java.util.Date date) {
            return date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
        }
        String text = String.valueOf(value).replace('T', ' ');
        return LocalDateTime.parse(text.length() > 19 ? text.substring(0, 19) : text, DATETIME);
    }

    public static String dateText(LocalDate date) {
        return date == null ? null : date.format(DATE);
    }

    public static String dateTimeText(LocalDateTime dateTime) {
        return dateTime == null ? null : dateTime.format(DATETIME);
    }

    /** 百分比，保留 1 位小数；分母为 0 时返回 0。 */
    public static double ratio(long part, long total) {
        if (total <= 0) {
            return 0d;
        }
        return Math.round(part * 1000d / total) / 10d;
    }
}