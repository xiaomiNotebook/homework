package net.micode.notes.tool;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * M5：{@link NoteTextImporter} 的纯 JVM 单测。
 * 覆盖验收标准中的正常 / 空文件 / 非 UTF-8 / 超大文件四类分支。
 */
public class NoteTextImporterTest {

    private static InputStream streamOf(byte[] bytes) {
        return new ByteArrayInputStream(bytes);
    }

    @Test
    public void normalUtf8Text_succeedsAndStripsBom() {
        String body = "你好，便签\n第二行";
        byte[] withBom = new byte[] {
                (byte) 0xEF, (byte) 0xBB, (byte) 0xBF
        };
        byte[] payload = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] combined = new byte[withBom.length + payload.length];
        System.arraycopy(withBom, 0, combined, 0, withBom.length);
        System.arraycopy(payload, 0, combined, withBom.length, payload.length);

        NoteTextImporter.Result r = NoteTextImporter.readUtf8Text(streamOf(combined));
        assertEquals(NoteTextImporter.RESULT_SUCCESS, r.result);
        assertNotNull(r.text);
        // BOM 必须被去掉，正文与原始内容一致
        assertEquals(body, r.text);
        assertFalse(r.text.startsWith("﻿"));
    }

    @Test
    public void plainAsciiText_succeeds() {
        NoteTextImporter.Result r =
                NoteTextImporter.readUtf8Text(streamOf("hello notes".getBytes()));
        assertEquals(NoteTextImporter.RESULT_SUCCESS, r.result);
        assertEquals("hello notes", r.text);
    }

    @Test
    public void emptyFile_returnsEmpty() {
        NoteTextImporter.Result r = NoteTextImporter.readUtf8Text(streamOf(new byte[0]));
        assertEquals(NoteTextImporter.RESULT_EMPTY, r.result);
        assertNull(r.text);
    }

    @Test
    public void bomOnly_returnsEmpty() {
        // 只有 BOM 没有正文，视为空内容
        NoteTextImporter.Result r = NoteTextImporter.readUtf8Text(streamOf(new byte[] {
                (byte) 0xEF, (byte) 0xBB, (byte) 0xBF
        }));
        assertEquals(NoteTextImporter.RESULT_EMPTY, r.result);
    }

    @Test
    public void invalidUtf8_returnsInvalidUtf8() {
        // 0xFF 不是合法的 UTF-8 起始字节
        byte[] bad = new byte[] {
                (byte) 0xFF, (byte) 0xFE, 0x61
        };
        NoteTextImporter.Result r = NoteTextImporter.readUtf8Text(streamOf(bad));
        assertEquals(NoteTextImporter.RESULT_INVALID_UTF8, r.result);
        assertNull(r.text);
    }

    @Test
    public void truncatedMultiByte_returnsInvalidUtf8() {
        // 一个合法的三字节序列只给了前两个，被截断
        byte[] truncated = new byte[] {
                (byte) 0xE4, (byte) 0xBD
        };
        NoteTextImporter.Result r = NoteTextImporter.readUtf8Text(streamOf(truncated));
        assertEquals(NoteTextImporter.RESULT_INVALID_UTF8, r.result);
    }

    @Test
    public void tooLargeFile_returnsTooLarge() {
        byte[] big = new byte[NoteTextImporter.MAX_BYTES + 1024];
        // 用合法的 ASCII 填充，保证不是因"非法 UTF-8"被拦截
        for (int i = 0; i < big.length; i++) {
            big[i] = (byte) 'a';
        }
        NoteTextImporter.Result r = NoteTextImporter.readUtf8Text(streamOf(big));
        assertEquals(NoteTextImporter.RESULT_TOO_LARGE, r.result);
        assertNull(r.text);
    }

    @Test
    public void exactlyMaxBytes_succeeds() {
        byte[] max = new byte[NoteTextImporter.MAX_BYTES];
        for (int i = 0; i < max.length; i++) {
            max[i] = (byte) 'a';
        }
        NoteTextImporter.Result r = NoteTextImporter.readUtf8Text(streamOf(max));
        assertEquals(NoteTextImporter.RESULT_SUCCESS, r.result);
        assertEquals(NoteTextImporter.MAX_BYTES, r.text.length());
    }

    @Test
    public void nullStream_returnsIoError() {
        NoteTextImporter.Result r = NoteTextImporter.readUtf8Text(null);
        assertEquals(NoteTextImporter.RESULT_IO_ERROR, r.result);
    }

    @Test
    public void isValidUtf8_detectsValidAndInvalid() {
        // 合法：ASCII + 一个完整的三字节中文（"中"）
        byte[] valid = "a".concat("中").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(NoteTextImporter.isValidUtf8(valid, 0));

        // 非法：孤立的跟随字节 10xxxxxx
        byte[] invalid = new byte[] {
                (byte) 0x80
        };
        assertFalse(NoteTextImporter.isValidUtf8(invalid, 0));
    }
}
