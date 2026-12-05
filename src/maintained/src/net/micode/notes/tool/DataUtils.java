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

import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.OperationApplicationException;
import android.database.Cursor;
import android.os.RemoteException;
import android.preference.PreferenceManager;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.CallNote;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.ui.NotesListAdapter.AppWidgetAttribute;

import java.util.ArrayList;
import java.util.HashSet;


/**
 * 便签数据操作的静态工具类。
 *
 * <p>职责：把对 note/data 表的常用操作封装为无状态静态方法，供 UI/同步层复用，包括：
 * 批量删除、批量移动便签到文件夹、各类存在性判断、文件夹重名校验、桌面小部件收集、
 * 由通话便签反查号码、以及摘要(snippet)的读取与格式化。</p>
 *
 * <p>设计意图：统一数据访问入口，屏蔽 ContentResolver/ContentProviderOperation 的细节，
 * 让上层以"业务语义"调用(如"把一批便签移到某文件夹")。</p>
 *
 * <p>注意：入参 resolver 由调用方提供，本类不持有 Context，全部方法为无状态静态方法。</p>
 */
public class DataUtils {
    public static final String TAG = "DataUtils";
    /**
     * 批量删除便签(按 id 集合)。
     * 边界：ids 为 null 或空时直接返回 true(视作"无事可做即成功")。
     * 保护：显式跳过根文件夹(ID_ROOT_FOLDER)；其余系统文件夹(回收站/临时/通话记录)在此未判，
     * 依赖 {@link net.micode.notes.data.NotesProvider#delete} 对 id<=0 的拦截。
     * 返回值：true 表示批量删除成功，false 表示失败(异常或结果为空)。
     */
    public static boolean batchDeleteNotes(ContentResolver resolver, HashSet<Long> ids) {
        if (ids == null) {
            Log.d(TAG, "the ids is null");
            return true;
        }
        if (ids.size() == 0) {
            Log.d(TAG, "no id is in the hashset");
            return true;
        }

        ArrayList<ContentProviderOperation> operationList = new ArrayList<ContentProviderOperation>();
        for (long id : ids) {
            if(id == Notes.ID_ROOT_FOLDER) {
                Log.e(TAG, "Don't delete system folder root");
                continue;
            }
            ContentProviderOperation.Builder builder = ContentProviderOperation
                    .newDelete(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id));
            operationList.add(builder.build());
        }
        try {
            ContentProviderResult[] results = resolver.applyBatch(Notes.AUTHORITY, operationList);
            if (results == null || results.length == 0 || results[0] == null) {
                Log.d(TAG, "delete notes failed, ids:" + ids.toString());
                return false;
            }
            return true;
        } catch (RemoteException e) {
            Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
        } catch (OperationApplicationException e) {
            Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
        }
        return false;
    }

    /**
     * 把单条便签移动到目标文件夹：写入新的 PARENT_ID，记录原父文件夹(ORIGIN_PARENT_ID)
     * 并置 LOCAL_MODIFIED=1。移动会触发数据库触发器自动增减两端文件夹的便签计数。
     * 注意：方法名拼写错误，Foler 应为 Folder。
     */
    public static void moveNoteToFoler(ContentResolver resolver, long id, long srcFolderId, long desFolderId) {
        ContentValues values = new ContentValues();
        values.put(NoteColumns.PARENT_ID, desFolderId);
        values.put(NoteColumns.ORIGIN_PARENT_ID, srcFolderId);
        values.put(NoteColumns.LOCAL_MODIFIED, 1);
        resolver.update(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id), values, null, null);
    }

    /**
     * 批量把便签移动到目标文件夹(用 applyBatch 一次性提交)。
     * 边界：ids 为 null 时返回 true(无事可做即成功)；返回值语义同 batchDeleteNotes。
     */
    public static boolean batchMoveToFolder(ContentResolver resolver, HashSet<Long> ids,
            long folderId) {
        if (ids == null) {
            Log.d(TAG, "the ids is null");
            return true;
        }

        ArrayList<ContentProviderOperation> operationList = new ArrayList<ContentProviderOperation>();
        for (long id : ids) {
            ContentProviderOperation.Builder builder = ContentProviderOperation
                    .newUpdate(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id));
            builder.withValue(NoteColumns.PARENT_ID, folderId);
            builder.withValue(NoteColumns.LOCAL_MODIFIED, 1);
            operationList.add(builder.build());
        }

        try {
            ContentProviderResult[] results = resolver.applyBatch(Notes.AUTHORITY, operationList);
            if (results == null || results.length == 0 || results[0] == null) {
                Log.d(TAG, "delete notes failed, ids:" + ids.toString());
                return false;
            }
            return true;
        } catch (RemoteException e) {
            Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
        } catch (OperationApplicationException e) {
            Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
        }
        return false;
    }

    /**
     * M01：把普通便签软删除到回收站，并记录原父文件夹和本次删除时间。
     * 只修改位置与删除元数据，正文、背景、提醒、小部件、置顶和优先级均保持原值。
     */
    public static boolean moveToTrash(ContentResolver resolver, HashSet<Long> ids) {
        if (ids == null || ids.size() == 0) {
            return true;
        }
        long now = System.currentTimeMillis();
        ArrayList<ContentProviderOperation> operationList = new ArrayList<ContentProviderOperation>();
        for (long id : ids) {
            if (id <= 0) {
                continue;
            }
            long originParent = Notes.ID_ROOT_FOLDER;
            boolean canMove = false;
            Cursor cursor = resolver.query(
                    ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id),
                    new String[] { NoteColumns.PARENT_ID, NoteColumns.TYPE },
                    null, null, null);
            if (cursor != null) {
                if (cursor.moveToFirst()) {
                    originParent = cursor.getLong(0);
                    canMove = cursor.getInt(1) == Notes.TYPE_NOTE
                            && originParent != Notes.ID_TRASH_FOLER;
                }
                cursor.close();
            }
            if (!canMove) {
                continue;
            }
            ContentProviderOperation.Builder builder = ContentProviderOperation
                    .newUpdate(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id));
            builder.withValue(NoteColumns.PARENT_ID, Notes.ID_TRASH_FOLER);
            builder.withValue(NoteColumns.ORIGIN_PARENT_ID, originParent);
            builder.withValue(NoteColumns.DELETED_DATE, now);
            builder.withValue(NoteColumns.LOCAL_MODIFIED, 1);
            operationList.add(builder.build());
        }
        if (operationList.isEmpty()) {
            return true;
        }
        try {
            ContentProviderResult[] results = resolver.applyBatch(Notes.AUTHORITY, operationList);
            return !(results == null || results.length == 0 || results[0] == null);
        } catch (RemoteException e) {
            Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
        } catch (OperationApplicationException e) {
            Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
        }
        return false;
    }

    /**
     * M01：恢复普通便签到原父文件夹并清空删除时间；原文件夹已不存在或仍在回收站时回到根目录。
     */
    public static boolean restoreFromTrash(ContentResolver resolver, HashSet<Long> ids) {
        if (ids == null || ids.size() == 0) {
            return true;
        }
        ArrayList<ContentProviderOperation> operationList = new ArrayList<ContentProviderOperation>();
        for (long id : ids) {
            Cursor cursor = resolver.query(
                    ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id),
                    new String[] { NoteColumns.ORIGIN_PARENT_ID, NoteColumns.PARENT_ID,
                            NoteColumns.TYPE },
                    null, null, null);
            long originParent = Notes.ID_ROOT_FOLDER;
            boolean canRestore = false;
            if (cursor != null) {
                if (cursor.moveToFirst()) {
                    originParent = cursor.getLong(0);
                    canRestore = cursor.getLong(1) == Notes.ID_TRASH_FOLER
                            && cursor.getInt(2) == Notes.TYPE_NOTE;
                }
                cursor.close();
            }
            if (!canRestore) {
                continue;
            }
            if (originParent == Notes.ID_TRASH_FOLER
                    || originParent == Notes.ID_TEMPARAY_FOLDER
                    || originParent < Notes.ID_CALL_RECORD_FOLDER
                    || (originParent > Notes.ID_ROOT_FOLDER
                            && !visibleInNoteDatabase(resolver, originParent, Notes.TYPE_FOLDER))) {
                originParent = Notes.ID_ROOT_FOLDER;
            }
            ContentProviderOperation.Builder builder = ContentProviderOperation
                    .newUpdate(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id));
            builder.withValue(NoteColumns.PARENT_ID, originParent);
            builder.withValue(NoteColumns.DELETED_DATE, 0);
            builder.withValue(NoteColumns.LOCAL_MODIFIED, 1);
            operationList.add(builder.build());
        }
        if (operationList.isEmpty()) {
            return true;
        }
        try {
            ContentProviderResult[] results = resolver.applyBatch(Notes.AUTHORITY, operationList);
            return !(results == null || results.length == 0 || results[0] == null);
        } catch (RemoteException e) {
            Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
        } catch (OperationApplicationException e) {
            Log.e(TAG, String.format("%s: %s", e.toString(), e.getMessage()));
        }
        return false;
    }

    /**
     * 永久删除一批便签(物理删除，不可恢复)。直接复用批量删除逻辑。
     */
    public static boolean permanentDelete(ContentResolver resolver, HashSet<Long> ids) {
        return batchDeleteNotes(resolver, ids);
    }

    /**
     * 清空回收站：物理删除其中的全部普通便签，data 表内容由数据库触发器级联删除。
     */
    public static boolean emptyTrash(ContentResolver resolver) {
        resolver.delete(Notes.CONTENT_NOTE_URI,
                NoteColumns.PARENT_ID + "=? AND " + NoteColumns.TYPE + "=?",
                new String[] { String.valueOf(Notes.ID_TRASH_FOLER),
                        String.valueOf(Notes.TYPE_NOTE) });
        return true;
    }

    /** 读取设置页持久化的保留天数，缺失或非法值使用默认 30 天。 */
    public static int getTrashRetentionDays(Context context) {
        String value = PreferenceManager.getDefaultSharedPreferences(context).getString(
                TrashPolicy.PREFERENCE_RETENTION_DAYS,
                String.valueOf(TrashPolicy.DEFAULT_RETENTION_DAYS));
        return TrashPolicy.parseRetentionDays(value);
    }

    /**
     * 启动时清理过期便签。旧版回收站数据没有删除时间，先补记当前时间，再按完整期限保留。
     * 返回本次物理删除的便签数量。
     */
    public static int deleteExpiredNotes(ContentResolver resolver, long now, int retentionDays) {
        ContentValues legacyDeletedDate = new ContentValues();
        legacyDeletedDate.put(NoteColumns.DELETED_DATE, now);
        resolver.update(Notes.CONTENT_NOTE_URI, legacyDeletedDate,
                NoteColumns.PARENT_ID + "=" + Notes.ID_TRASH_FOLER
                        + " AND " + NoteColumns.TYPE + "=" + Notes.TYPE_NOTE
                        + " AND " + NoteColumns.DELETED_DATE + "=0",
                new String[0]);

        long cutoff = now - TrashPolicy.normalizeRetentionDays(retentionDays)
                * TrashPolicy.DAY_IN_MILLIS;
        return resolver.delete(Notes.CONTENT_NOTE_URI,
                NoteColumns.PARENT_ID + "=? AND " + NoteColumns.TYPE + "=? AND "
                        + NoteColumns.DELETED_DATE + ">0 AND "
                        + NoteColumns.DELETED_DATE + "<=?",
                new String[] { String.valueOf(Notes.ID_TRASH_FOLER),
                        String.valueOf(Notes.TYPE_NOTE), String.valueOf(cutoff) });
    }

    /**
     * 统计回收站中便签的数量(仅计 TYPE_NOTE，不计系统文件夹行)。
     */
    public static int getTrashCount(ContentResolver resolver) {
        Cursor cursor = resolver.query(Notes.CONTENT_NOTE_URI,
                new String[] { "COUNT(*)" },
                NoteColumns.PARENT_ID + "=? AND " + NoteColumns.TYPE + "=?",
                new String[] { String.valueOf(Notes.ID_TRASH_FOLER), String.valueOf(Notes.TYPE_NOTE) },
                null);
        int count = 0;
        if (cursor != null) {
            if (cursor.moveToFirst()) {
                count = cursor.getInt(0);
            }
            cursor.close();
        }
        return count;
    }

    /**
     * Get the all folder count except system folders {@link Notes#TYPE_SYSTEM}}
     *
     * 统计用户创建的文件夹数量：仅计 TYPE_FOLDER 且不在回收站中的行(排除系统文件夹)。
     * 常用于限制用户可建文件夹的总数。
     */
    public static int getUserFolderCount(ContentResolver resolver) {
        Cursor cursor =resolver.query(Notes.CONTENT_NOTE_URI,
                new String[] { "COUNT(*)" },
                NoteColumns.TYPE + "=? AND " + NoteColumns.PARENT_ID + "<>?",
                new String[] { String.valueOf(Notes.TYPE_FOLDER), String.valueOf(Notes.ID_TRASH_FOLER)},
                null);

        int count = 0;
        if(cursor != null) {
            if(cursor.moveToFirst()) {
                try {
                    count = cursor.getInt(0);
                } catch (IndexOutOfBoundsException e) {
                    Log.e(TAG, "get folder count failed:" + e.toString());
                } finally {
                    cursor.close();
                }
            }
        }
        return count;
    }

    /**
     * 判断某 id 的记录在 note 表中是否"可见"：类型匹配给定 type 且不在回收站。
     * 用于区分待展示的便签/文件夹与已进回收站的对象。
     */
    public static boolean visibleInNoteDatabase(ContentResolver resolver, long noteId, int type) {
        Cursor cursor = resolver.query(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, noteId),
                null,
                NoteColumns.TYPE + "=? AND " + NoteColumns.PARENT_ID + "<>" + Notes.ID_TRASH_FOLER,
                new String [] {String.valueOf(type)},
                null);

        boolean exist = false;
        if (cursor != null) {
            if (cursor.getCount() > 0) {
                exist = true;
            }
            cursor.close();
        }
        return exist;
    }

    /** 判断 note 表中是否存在指定 id 且类型匹配的行(允许位于回收站，用于只读查看已删除便签)。 */
    public static boolean noteExistsInDatabase(ContentResolver resolver, long noteId, int type) {
        Cursor cursor = resolver.query(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, noteId),
                null,
                NoteColumns.TYPE + "=?",
                new String [] {String.valueOf(type)},
                null);

        boolean exist = false;
        if (cursor != null) {
            if (cursor.getCount() > 0) {
                exist = true;
            }
            cursor.close();
        }
        return exist;
    }

    /** 判断 note 表中是否存在指定 id 的行(不区分类型、是否在回收站)。 */
    public static boolean existInNoteDatabase(ContentResolver resolver, long noteId) {
        Cursor cursor = resolver.query(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, noteId),
                null, null, null, null);

        boolean exist = false;
        if (cursor != null) {
            if (cursor.getCount() > 0) {
                exist = true;
            }
            cursor.close();
        }
        return exist;
    }

    /** 判断 data 表中是否存在指定 id 的数据行。 */
    public static boolean existInDataDatabase(ContentResolver resolver, long dataId) {
        Cursor cursor = resolver.query(ContentUris.withAppendedId(Notes.CONTENT_DATA_URI, dataId),
                null, null, null, null);

        boolean exist = false;
        if (cursor != null) {
            if (cursor.getCount() > 0) {
                exist = true;
            }
            cursor.close();
        }
        return exist;
    }

    /**
     * 校验"同名可见文件夹"是否已存在：仅比对 TYPE_FOLDER 且不在回收站中的文件夹名。
     * 用于新建/重命名文件夹时防止重名。返回 true 表示名字已被占用。
     */
    public static boolean checkVisibleFolderName(ContentResolver resolver, String name) {
        Cursor cursor = resolver.query(Notes.CONTENT_NOTE_URI, null,
                NoteColumns.TYPE + "=" + Notes.TYPE_FOLDER +
                " AND " + NoteColumns.PARENT_ID + "<>" + Notes.ID_TRASH_FOLER +
                " AND " + NoteColumns.SNIPPET + "=?",
                new String[] { name }, null);
        boolean exist = false;
        if(cursor != null) {
            if(cursor.getCount() > 0) {
                exist = true;
            }
            cursor.close();
        }
        return exist;
    }

    /**
     * 读取某文件夹下所有便签绑定的桌面小部件信息(WIDGET_ID + WIDGET_TYPE)。
     * 返回 null 表示该文件夹下无任何记录；否则返回去重后的集合。
     */
    public static HashSet<AppWidgetAttribute> getFolderNoteWidget(ContentResolver resolver, long folderId) {
        Cursor c = resolver.query(Notes.CONTENT_NOTE_URI,
                new String[] { NoteColumns.WIDGET_ID, NoteColumns.WIDGET_TYPE },
                NoteColumns.PARENT_ID + "=?",
                new String[] { String.valueOf(folderId) },
                null);

        HashSet<AppWidgetAttribute> set = null;
        if (c != null) {
            if (c.moveToFirst()) {
                set = new HashSet<AppWidgetAttribute>();
                do {
                    try {
                        AppWidgetAttribute widget = new AppWidgetAttribute();
                        widget.widgetId = c.getInt(0);
                        widget.widgetType = c.getInt(1);
                        set.add(widget);
                    } catch (IndexOutOfBoundsException e) {
                        Log.e(TAG, e.toString());
                    }
                } while (c.moveToNext());
            }
            c.close();
        }
        return set;
    }

    /**
     * 由便签 id 反查其通话记录号码(CallNote.PHONE_NUMBER)。查不到时返回空串 ""(而非 null)。
     */
    public static String getCallNumberByNoteId(ContentResolver resolver, long noteId) {
        Cursor cursor = resolver.query(Notes.CONTENT_DATA_URI,
                new String [] { CallNote.PHONE_NUMBER },
                CallNote.NOTE_ID + "=? AND " + CallNote.MIME_TYPE + "=?",
                new String [] { String.valueOf(noteId), CallNote.CONTENT_ITEM_TYPE },
                null);

        if (cursor != null && cursor.moveToFirst()) {
            try {
                return cursor.getString(0);
            } catch (IndexOutOfBoundsException e) {
                Log.e(TAG, "Get call number fails " + e.toString());
            } finally {
                cursor.close();
            }
        }
        return "";
    }

    /**
     * 依据"通话时间 + 号码"定位对应的便签 id(号码用 PHONE_NUMBERS_EQUAL 做号码等价比较，
     * 以兼容不同格式)。查不到时返回 0。
     */
    public static long getNoteIdByPhoneNumberAndCallDate(ContentResolver resolver, String phoneNumber, long callDate) {
        Cursor cursor = resolver.query(Notes.CONTENT_DATA_URI,
                new String [] { CallNote.NOTE_ID },
                CallNote.CALL_DATE + "=? AND " + CallNote.MIME_TYPE + "=? AND PHONE_NUMBERS_EQUAL("
                + CallNote.PHONE_NUMBER + ",?)",
                new String [] { String.valueOf(callDate), CallNote.CONTENT_ITEM_TYPE, phoneNumber },
                null);

        if (cursor != null) {
            if (cursor.moveToFirst()) {
                try {
                    return cursor.getLong(0);
                } catch (IndexOutOfBoundsException e) {
                    Log.e(TAG, "Get call note id fails " + e.toString());
                }
            }
            cursor.close();
        }
        return 0;
    }

    /**
     * 读取便签的摘要(SNIPPET)。
     * 边界/异常：只有在 query 返回的 cursor 为 null 时才抛 IllegalArgumentException；
     * 若查询成功但无匹配行，则返回空串——两种"查不到"的情形处理不一致(应统一)。
     */
    public static String getSnippetById(ContentResolver resolver, long noteId) {
        Cursor cursor = resolver.query(Notes.CONTENT_NOTE_URI,
                new String [] { NoteColumns.SNIPPET },
                NoteColumns.ID + "=?",
                new String [] { String.valueOf(noteId)},
                null);

        if (cursor != null) {
            String snippet = "";
            if (cursor.moveToFirst()) {
                snippet = cursor.getString(0);
            }
            cursor.close();
            return snippet;
        }
        throw new IllegalArgumentException("Note is not found with id: " + noteId);
    }

    /**
     * 把摘要规范化为"单行展示"：去除首尾空白，并只保留第一行(截到首个换行符之前)。
     * snippet 为 null 时原样返回 null。
     */
    public static String getFormattedSnippet(String snippet) {
        if (snippet != null) {
            snippet = snippet.trim();
            int index = snippet.indexOf('\n');
            if (index != -1) {
                snippet = snippet.substring(0, index);
            }
        }
        return snippet;
    }
}
