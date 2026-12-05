/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.micode.notes.tool;

/** M01：回收站保留期限的纯计算规则，便于在 JVM 单元测试中覆盖时间边界。 */
public final class TrashPolicy {
    public static final String PREFERENCE_RETENTION_DAYS = "pref_key_trash_retention_days";
    public static final int DEFAULT_RETENTION_DAYS = 30;
    public static final long DAY_IN_MILLIS = 24L * 60L * 60L * 1000L;

    private TrashPolicy() {
    }

    public static int parseRetentionDays(String value) {
        try {
            return normalizeRetentionDays(Integer.parseInt(value));
        } catch (NumberFormatException e) {
            return DEFAULT_RETENTION_DAYS;
        }
    }

    public static int normalizeRetentionDays(int days) {
        return days > 0 ? days : DEFAULT_RETENTION_DAYS;
    }

    /** deletedDate=0 是旧版回收站数据，需先补记时间，不在本次清理中直接删除。 */
    public static boolean isExpired(long deletedDate, long now, int retentionDays) {
        return deletedDate > 0 && now >= getExpirationTime(deletedDate, retentionDays);
    }

    /** 剩余天数向上取整；刚删除时显示完整期限，到期后固定为 0。 */
    public static int getRemainingDays(long deletedDate, long now, int retentionDays) {
        if (deletedDate <= 0) {
            return normalizeRetentionDays(retentionDays);
        }
        long remainingMillis = getExpirationTime(deletedDate, retentionDays) - now;
        if (remainingMillis <= 0) {
            return 0;
        }
        long days = (remainingMillis + DAY_IN_MILLIS - 1) / DAY_IN_MILLIS;
        return (int) Math.min(days, Integer.MAX_VALUE);
    }

    private static long getExpirationTime(long deletedDate, int retentionDays) {
        return deletedDate + normalizeRetentionDays(retentionDays) * DAY_IN_MILLIS;
    }
}
