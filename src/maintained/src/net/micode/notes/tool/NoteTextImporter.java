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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * M5（从 UTF-8 纯文本导入新便签）的核心解析器。
 *
 * <p>职责单一、可在没有 Android 运行时的环境下单测：只负责把一个 {@link InputStream}
 * 的字节按 UTF-8 解码成文本字符串，不直接触碰数据库或 UI。Activity 负责文件选择与落库，
 * 本类负责"读字节 → 去 BOM → UTF-8 解码 → 判定结果"。</p>
 *
 * <p>解码规则：</p>
 * <ul>
 *   <li>跳过文件开头的 UTF-8 BOM（{@code EF BB BF}），避免便签正文混入零宽字符；</li>
 *   <li>严格按 UTF-8 解码：任何非法字节序列都判定为 {@link #RESULT_INVALID_UTF8}，
 *       而不是用替换字符硬吞，从而保证"非 UTF-8 文件不被错误导入"；</li>
 *   <li>读取长度超过 {@link #MAX_BYTES} 的文件直接判定为 {@link #RESULT_TOO_LARGE}，
 *       避免一次性把超大文件读进内存；</li>
 *   <li>解码后为空（长度 0）判定为 {@link #RESULT_EMPTY}，不创建便签。</li>
 * </ul>
 */
public final class NoteTextImporter {

    /** 导入成功，{@code text} 为解码后的便签正文。 */
    public static final int RESULT_SUCCESS = 0;

    /** 文件内容为空（解码后长度 0），不创建便签。 */
    public static final int RESULT_EMPTY = 1;

    /** 不是合法 UTF-8（含非法字节序列），不创建便签。 */
    public static final int RESULT_INVALID_UTF8 = 2;

    /** 文件过大（超过 {@link #MAX_BYTES} 字节），不创建便签。 */
    public static final int RESULT_TOO_LARGE = 3;

    /** 读取过程发生 I/O 错误（流被关闭、内容提供者无响应等）。 */
    public static final int RESULT_IO_ERROR = 4;

    /** 单次导入允许的最大字节数：1 MB，足够单条便签，又能挡住异常超大文件。 */
    public static final int MAX_BYTES = 1 * 1024 * 1024;

    /** UTF-8 BOM 的三个字节：EF BB BF。 */
    private static final int BOM_0 = 0xEF;
    private static final int BOM_1 = 0xBB;
    private static final int BOM_2 = 0xBF;

    /** 解析结果：{@link #result} 为上述 RESULT_*，{@link #text} 仅在成功时有效。 */
    public static final class Result {
        public final int result;
        public final String text;

        public Result(int result, String text) {
            this.result = result;
            this.text = text;
        }
    }

    private NoteTextImporter() {
        // 工具类，不实例化
    }

    /**
     * 从输入流读取并解码为便签文本。调用方负责在 finally 中关闭 {@code in}。
     *
     * @param in 指向所选文件的输入流（UTF-8 纯文本）
     * @return 解析结果；成功时 {@link Result#text} 为去掉 BOM 后的正文
     */
    public static Result readUtf8Text(InputStream in) {
        if (in == null) {
            return new Result(RESULT_IO_ERROR, null);
        }

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int total = 0;
        try {
            int len;
            while ((len = in.read(chunk)) != -1) {
                total += len;
                if (total > MAX_BYTES) {
                    return new Result(RESULT_TOO_LARGE, null);
                }
                buffer.write(chunk, 0, len);
            }
        } catch (IOException e) {
            // 读取失败统一通过 RESULT_IO_ERROR 返回，由调用方（Activity）负责提示。
            return new Result(RESULT_IO_ERROR, null);
        }

        byte[] bytes = buffer.toByteArray();
        if (bytes.length == 0) {
            return new Result(RESULT_EMPTY, null);
        }

        int start = 0;
        // 跳过开头的 UTF-8 BOM
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == BOM_0
                && (bytes[1] & 0xFF) == BOM_1
                && (bytes[2] & 0xFF) == BOM_2) {
            start = 3;
        }

        // 先做严格的 UTF-8 结构校验：任何非法字节序列都判为非 UTF-8，
        // 不依赖 String 构造器（它对非法序列会用替换字符硬吞，无法据此判定）。
        if (!isValidUtf8(bytes, start)) {
            return new Result(RESULT_INVALID_UTF8, null);
        }

        String text = new String(bytes, start, bytes.length - start,
                java.nio.charset.StandardCharsets.UTF_8);

        if (text.length() == 0) {
            return new Result(RESULT_EMPTY, null);
        }
        return new Result(RESULT_SUCCESS, text);
    }

    /**
     * 逐字节校验从 {@code offset} 起的字节序列是否为合法 UTF-8。
     * 只校验结构，不分配字符串，便于单测直接判定"非 UTF-8 文件"。
     */
    static boolean isValidUtf8(byte[] bytes, int offset) {
        int i = offset;
        int n = bytes.length;
        while (i < n) {
            int b = bytes[i] & 0xFF;
            int extra; // 后续跟随字节数
            if (b <= 0x7F) {
                extra = 0;
            } else if ((b >> 5) == 0x6) { // 110xxxxx
                extra = 1;
            } else if ((b >> 4) == 0xE) { // 1110xxxx
                extra = 2;
            } else if ((b >> 3) == 0x1E) { // 11110xxx
                extra = 3;
            } else {
                return false; // 非法起始字节（10xxxxxx 单独出现、或 11111xxx）
            }
            if (i + extra >= n) {
                return false; // 序列被截断
            }
            for (int j = 1; j <= extra; j++) {
                // 跟随字节必须是 10xxxxxx：高 2 位为 10，其余 6 位任意。
                // 掩码用 0xC0（而非 0xE0），否则 0xA0/0xAD 这类合法字节会被误判为非法。
                if ((bytes[i + j] & 0xC0) != 0x80) {
                    return false;
                }
            }
            i += extra + 1;
        }
        return true;
    }
}
