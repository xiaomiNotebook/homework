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

/**
 * M04 的单条待办数据模型。
 *
 * <p>职责边界：只承载“任务标题 + 日期 + 优先级”三个字段，不做 JSON 解析、不做日期识别，
 * 也不依赖 Android。解析由 {@link TodoParser} 完成，界面交互由
 * {@code net.micode.notes.ui.TodoExtractActivity} 完成。
 *
 * <p>“未指定”约定：原文没有明确写出日期或优先级时，对应字段保持 null，由界面统一显示
 * “未指定”。模型层不写死任何提示文案，避免界面语言切换后出现中英混排，也避免 AI 编造日期。
 */
public class TodoItem {

    /** 任务标题，非空才视为有效待办。 */
    private String mTitle;

    /** 原文中明确出现的日期描述；null 表示原文未提及。 */
    private String mDate;

    /** 原文中明确出现的优先级描述；null 表示原文未提及。 */
    private String mPriority;

    public TodoItem() {
    }

    public TodoItem(String title) {
        mTitle = title;
    }

    public String getTitle() {
        return mTitle;
    }

    public void setTitle(String title) {
        mTitle = title;
    }

    public String getDate() {
        return mDate;
    }

    /**
     * 设置日期描述。传入 null 或空白串都归一化为 null，表示“未指定”。
     */
    public void setDate(String date) {
        mDate = isEmpty(date) ? null : date;
    }

    public String getPriority() {
        return mPriority;
    }

    /**
     * 设置优先级描述。传入 null 或空白串都归一化为 null，表示“未指定”。
     */
    public void setPriority(String priority) {
        mPriority = isEmpty(priority) ? null : priority;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().length() == 0;
    }
}
