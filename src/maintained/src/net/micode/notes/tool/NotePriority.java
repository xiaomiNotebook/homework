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

/** M02：便签优先级的稳定存储值与边界规则。 */
public final class NotePriority {
    public static final int LOW = 0;
    public static final int MEDIUM = 1;
    public static final int HIGH = 2;

    private NotePriority() {
    }

    /** 非法或未来版本的值按默认中优先级处理，避免排序和展示出现未知分支。 */
    public static int normalize(int priority) {
        if (priority == LOW || priority == HIGH) {
            return priority;
        }
        return MEDIUM;
    }
}
