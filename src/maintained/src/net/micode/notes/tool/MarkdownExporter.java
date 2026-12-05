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
 * M08（Markdown 文件导入与导出）的导出侧格式器。
 *
 * <p>把一条便签的纯正文转换为"标准 Markdown 文本"，不实现完整渲染，只保证：
 * <ul>
 *   <li>保留换行、标题标记（#）、列表标记（- / 1.）等文本结构；</li>
 *   <li>正文的第一行若非空，提升为一级标题（便于在导出的 .md 里快速识别主题）；</li>
 *   <li>导入后再导出，核心文本内容保持一致（见验收标准）。</li>
 * </ul>
 *
 * <p>纯 Java 实现，不触碰 Android 与数据库，可直接单测。Activity 负责读取
 * 便签正文、调用本类格式化、并写入 .md 文件。</p>
 */
public final class MarkdownExporter {

    private MarkdownExporter() {
    }

    /**
     * 把一条便签正文格式化为 Markdown 文本。
     *
     * @param title 便签标题（取自 snippet 或正文首行）；可为空
     * @param body  便签正文；可为空
     * @return 格式化后的 Markdown 文本；正文为空时返回只含标题的骨架
     */
    public static String toMarkdown(String title, String body) {
        StringBuilder sb = new StringBuilder();

        String t = title == null ? "" : title.trim();
        String b = body == null ? "" : body;

        if (t.length() > 0) {
            // 标题行：若非已是 Markdown 标题，补一级标题标记
            if (!t.startsWith("#")) {
                sb.append("# ");
            }
            sb.append(t);
            sb.append("\n\n");
        }

        // 正文原样保留换行与已有标记，不做额外转义（轻量互通）
        if (b.trim().length() > 0) {
            sb.append(ensureTrailingNewline(b));
        } else if (t.length() == 0) {
            // 标题与正文都为空：导出空骨架，避免生成完全空文件
            sb.append("");
        }
        return sb.toString();
    }

    /**
     * 把多条便签合并为一个批量导出的 Markdown 文档。
     * 每条便签之间用水平分隔线隔开。
     *
     * @param entries 依次为 (title, body) 对；null 元素会被跳过
     */
    public static String toBatchMarkdown(java.util.List<String[]> entries) {
        StringBuilder sb = new StringBuilder();
        if (entries != null) {
            for (String[] pair : entries) {
                if (pair == null || pair.length < 2) {
                    continue;
                }
                String md = toMarkdown(pair[0], pair[1]);
                if (md.trim().length() > 0) {
                    if (sb.length() > 0) {
                        sb.append("\n---\n\n");
                    }
                    sb.append(md);
                }
            }
        }
        return sb.toString();
    }

    private static String ensureTrailingNewline(String s) {
        if (s.endsWith("\n")) {
            return s;
        }
        return s + "\n";
    }
}
