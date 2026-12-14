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

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.DataConstants;
import net.micode.notes.data.NotesDatabaseHelper;
import net.micode.notes.data.NotesDatabaseHelper.TABLE;

/**
 * M05 便签历史版本的读写工具。
 *
 * <p>历史正文取的是 {@code data.content}，不是 {@code note.snippet}：snippet 只是触发器
 * 维护的摘要，可能被截断或替换换行，不能用于恢复完整便签。</p>
 *
 * <p>注意：{@code note_history} 没有暴露给 ContentProvider，所以这里直接使用
 * {@link NotesDatabaseHelper} 的单例数据库。单例数据库由整个进程共享，<b>不要关闭 db</b>；
 * 每次查询结束后只关闭 Cursor。</p>
 */
public class HistoryUtils {

    private static final String TAG = "M05_DEBUG";
    private static final int MAX_HISTORY = 10;

    /**
     * 通过 ContentResolver 读取便签当前的正文（旧版本）。
     * 必须在 {@code getWorkingText()} / {@code WorkingNote.saveNote()} 之前调用。
     */
    public static String getDbContent(Context context, long noteId) {
        if (noteId <= 0) {
            return "";
        }

        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                    Notes.CONTENT_DATA_URI,
                    new String[]{DataColumns.CONTENT},
                    DataColumns.NOTE_ID + "=? AND " + DataColumns.MIME_TYPE + "=?",
                    new String[]{String.valueOf(noteId), DataConstants.NOTE},
                    DataColumns.ID + " DESC");
            if (cursor != null && cursor.moveToFirst()) {
                String content = cursor.getString(0);
                return content == null ? "" : content;
            }
        } catch (Exception e) {
            Log.e(TAG, "getDbContent failed, noteId=" + noteId, e);
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return "";
    }

    /**
     * 保存一条历史快照，并只保留该便签最新的 {@link #MAX_HISTORY} 条。
     */
    public static void saveHistory(Context context, long noteId, String content) {
        if (noteId <= 0 || content == null || content.trim().isEmpty()) {
            return;
        }

        SQLiteDatabase db = NotesDatabaseHelper.getInstance(
                context.getApplicationContext()).getWritableDatabase();

        ContentValues values = new ContentValues();
        values.put("note_id", noteId);
        values.put("content", content);
        values.put("modified_date", System.currentTimeMillis());
        long rowId = db.insert(TABLE.NOTE_HISTORY, null, values);
        if (rowId == -1) {
            Log.e(TAG, "insert history failed, noteId=" + noteId);
            return;
        }
        Log.d(TAG, "history inserted, noteId=" + noteId + ", rowId=" + rowId);

        // 只保留最新 10 条。注意不能按“第 11 条的 _id 之后”删除，否则会把最新记录删掉。
        db.execSQL(
                "DELETE FROM " + TABLE.NOTE_HISTORY
                        + " WHERE note_id = ? AND _id NOT IN ("
                        + "SELECT _id FROM " + TABLE.NOTE_HISTORY
                        + " WHERE note_id = ? ORDER BY modified_date DESC, _id DESC LIMIT "
                        + MAX_HISTORY + ")",
                new Object[]{noteId, noteId});
    }

    /**
     * 查询某条便签的历史版本，按时间倒序。
     *
     * <p>返回的 Cursor 由调用方负责 close；数据库连接是进程单例，不能在这里 close。</p>
     */
    public static Cursor getHistoryCursor(Context context, long noteId) {
        SQLiteDatabase db = NotesDatabaseHelper.getInstance(
                context.getApplicationContext()).getReadableDatabase();
        return db.query(
                TABLE.NOTE_HISTORY,
                new String[]{"_id", "content", "modified_date"},
                "note_id=?",
                new String[]{String.valueOf(noteId)},
                null,
                null,
                "modified_date DESC, _id DESC");
    }
}
