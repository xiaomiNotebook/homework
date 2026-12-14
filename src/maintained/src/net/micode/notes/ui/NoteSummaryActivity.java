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

package net.micode.notes.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.os.AsyncTask;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.View.OnClickListener;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import net.micode.notes.R;
import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.data.Notes.TextNote;
import net.micode.notes.model.WorkingNote;
import net.micode.notes.tool.AiClient.Error;
import net.micode.notes.tool.AiConfig;
import net.micode.notes.tool.AiSettings;
import net.micode.notes.tool.AiSummaryController;
import net.micode.notes.tool.AiSummaryController.Result;
import net.micode.notes.tool.ResourceParser;
import net.micode.notes.tool.SummaryParser.Summary;

import java.util.List;

/**
 * M03 AI 智能摘要结果页（成员 2）。
 *
 * <p>职责边界：本页只做“读取正文 → 用户确认 → 异步请求 → 展示结果 → 复制/另存”，
 * 摘要逻辑全部在 {@link AiSummaryController} 中，网络协议在公共 AI 服务中，
 * 两者都不依赖 Android，便于单元测试。
 *
 * <p>数据安全：
 * <ul>
 *   <li>用户主动点击菜单并确认后才发送正文，未确认不发起任何请求；</li>
 *   <li>配置从应用私有目录读取，未配置时走本地模拟，绝不外发；</li>
 *   <li>本页只读原便签，另存结果会创建一条全新的便签，不覆盖原文。</li>
 * </ul>
 *
 * <p>生命周期：{@link SummaryTask} 在 onDestroy 时取消，避免页面退出后回调更新界面。
 */
public class NoteSummaryActivity extends Activity implements OnClickListener {

    /** Intent 中传递便签 id 的键，值为 long。 */
    public static final String EXTRA_NOTE_ID = "note_id";

    private TextView mStatusView;

    private TextView mSummaryView;

    private TextView mPointsView;

    private TextView mKeywordsView;

    private Button[] mActionButtons;

    private ProgressDialog mProgress;

    private SummaryTask mTask;

    private AiConfig mConfig;

    private long mNoteId;

    private String mContent = "";

    private Summary mSummary;

    private boolean mConfirmed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_note_summary);
        setTitle(R.string.summary_title);

        mStatusView = (TextView) findViewById(R.id.tv_summary_status);
        mSummaryView = (TextView) findViewById(R.id.tv_summary_text);
        mPointsView = (TextView) findViewById(R.id.tv_summary_points);
        mKeywordsView = (TextView) findViewById(R.id.tv_summary_keywords);
        mActionButtons = new Button[] {
                (Button) findViewById(R.id.btn_summary_copy),
                (Button) findViewById(R.id.btn_summary_save),
                (Button) findViewById(R.id.btn_summary_regenerate)
        };
        for (Button button : mActionButtons) {
            button.setOnClickListener(this);
        }
        findViewById(R.id.btn_summary_back).setOnClickListener(this);

        mNoteId = getIntent().getLongExtra(EXTRA_NOTE_ID, -1);
        mConfig = AiSettings.load(this);
        mContent = loadNoteContent(mNoteId);
        setActionsEnabled(false);

        if (TextUtils.isEmpty(mContent)) {
            mStatusView.setText(R.string.summary_empty_note);
            return;
        }
        showConfirmDialog();
    }

    @Override
    protected void onDestroy() {
        if (mTask != null) {
            mTask.cancel(false);
            mTask = null;
        }
        if (mProgress != null && mProgress.isShowing()) {
            mProgress.dismiss();
            mProgress = null;
        }
        super.onDestroy();
    }

    @Override
    public void onClick(View view) {
        switch (view.getId()) {
            case R.id.btn_summary_back:
                finish();
                break;
            case R.id.btn_summary_copy:
                copyResult();
                break;
            case R.id.btn_summary_save:
                saveAsNewNote();
                break;
            case R.id.btn_summary_regenerate:
                startSummary();
                break;
            default:
                break;
        }
    }

    /** 用户主动确认后才允许发送正文；演示模式下也先确认，行为一致。 */
    private void showConfirmDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.summary_confirm_title)
                .setMessage(R.string.summary_confirm_message)
                .setPositiveButton(R.string.summary_continue,
                        new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dialog, int which) {
                                mConfirmed = true;
                                startSummary();
                            }
                        })
                .setNegativeButton(R.string.summary_cancel,
                        new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dialog, int which) {
                                mConfirmed = false;
                                mStatusView.setText(R.string.summary_cancelled);
                            }
                        })
                .show();
    }

    private void startSummary() {
        if (!mConfirmed || TextUtils.isEmpty(mContent)) {
            return;
        }
        if (mTask != null && mTask.getStatus() == AsyncTask.Status.RUNNING) {
            return;
        }
        mStatusView.setText(mConfig.isMockMode() ? R.string.summary_mock_hint
                : R.string.summary_loading);
        mProgress = ProgressDialog.show(this, "", getString(R.string.summary_loading), true, false);
        setActionsEnabled(false);
        mTask = new SummaryTask();
        mTask.execute();
    }

    /** 后台调用公共 AI 服务；结果在主线程更新界面。 */
    private final class SummaryTask extends AsyncTask<Void, Void, Result> {

        @Override
        protected Result doInBackground(Void... params) {
            return new AiSummaryController().summarize(mConfig, mContent);
        }

        @Override
        protected void onPostExecute(Result result) {
            mTask = null;
            if (mProgress != null && mProgress.isShowing()) {
                mProgress.dismiss();
            }
            mProgress = null;
            if (isFinishing()) {
                return;
            }
            if (result == null || !result.isSuccess()) {
                setActionsEnabled(false);
                mStatusView.setText(errorMessage(result == null ? Error.TRANSPORT_ERROR
                        : result.error));
                return;
            }
            mSummary = result.summary;
            renderSummary(mSummary);
            setActionsEnabled(true);
            mStatusView.setText(mConfig.isMockMode()
                    ? getString(R.string.summary_mock_hint) : "");
        }
    }

    private void renderSummary(Summary summary) {
        mSummaryView.setText(TextUtils.isEmpty(summary.summary)
                ? getString(R.string.summary_no_points) : summary.summary);
        mPointsView.setText(formatLines(summary.keyPoints, R.string.summary_no_points));
        mKeywordsView.setText(formatJoined(summary.keywords, R.string.summary_no_keywords));
    }

    private String formatLines(List<String> items, int emptyResId) {
        if (items == null || items.isEmpty()) {
            return getString(emptyResId);
        }
        StringBuilder builder = new StringBuilder();
        for (String item : items) {
            builder.append("• ").append(item).append('\n');
        }
        return builder.toString().trim();
    }

    private String formatJoined(List<String> items, int emptyResId) {
        if (items == null || items.isEmpty()) {
            return getString(emptyResId);
        }
        StringBuilder builder = new StringBuilder();
        for (String item : items) {
            if (builder.length() > 0) {
                builder.append("  ");
            }
            builder.append(item);
        }
        return builder.toString();
    }

    private void copyResult() {
        if (mSummary == null) {
            return;
        }
        StringBuilder text = new StringBuilder();
        text.append(getString(R.string.summary_label_summary)).append(": ")
                .append(mSummary.summary).append('\n');
        text.append(getString(R.string.summary_label_points)).append(":\n")
                .append(formatLines(mSummary.keyPoints, R.string.summary_no_points))
                .append('\n');
        text.append(getString(R.string.summary_label_keywords)).append(": ")
                .append(formatJoined(mSummary.keywords, R.string.summary_no_keywords));

        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.summary_title),
                    text.toString()));
            Toast.makeText(this, R.string.summary_copied, Toast.LENGTH_SHORT).show();
        }
    }

    /** 另存为新便签：新建独立记录，绝不修改原文。 */
    private void saveAsNewNote() {
        if (mSummary == null) {
            return;
        }
        long folderId = loadFolderId(mNoteId);
        WorkingNote note = WorkingNote.createEmptyNote(this, folderId,
                -1, Notes.TYPE_WIDGET_INVALIDE, ResourceParser.BG_DEFAULT_COLOR);
        note.setWorkingText(buildNoteText(mSummary));
        Toast.makeText(this, note.saveNote() ? R.string.summary_saved
                : R.string.summary_save_failed, Toast.LENGTH_SHORT).show();
    }

    private String buildNoteText(Summary summary) {
        StringBuilder text = new StringBuilder();
        text.append(getString(R.string.summary_title)).append("\n\n");
        text.append(getString(R.string.summary_label_summary)).append("：")
                .append(summary.summary).append("\n\n");
        text.append(getString(R.string.summary_label_points)).append("：\n")
                .append(formatLines(summary.keyPoints, R.string.summary_no_points))
                .append("\n\n");
        text.append(getString(R.string.summary_label_keywords)).append("：")
                .append(formatJoined(summary.keywords, R.string.summary_no_keywords));
        return text.toString();
    }

    private void setActionsEnabled(boolean enabled) {
        for (Button button : mActionButtons) {
            button.setEnabled(enabled);
        }
    }

    /** 只读查询正文；便签不存在或非文本便签时返回空串。 */
    private String loadNoteContent(long noteId) {
        if (noteId <= 0) {
            return "";
        }
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(Notes.CONTENT_DATA_URI,
                    new String[] { DataColumns.CONTENT },
                    DataColumns.NOTE_ID + "=? AND " + DataColumns.MIME_TYPE + "=?",
                    new String[] { String.valueOf(noteId), TextNote.CONTENT_ITEM_TYPE },
                    null);
            if (cursor != null && cursor.moveToFirst()) {
                String content = cursor.getString(0);
                return content == null ? "" : content;
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return "";
    }

    /** 读取原便签所属文件夹，另存时保持一致；查询失败回落到根目录。 */
    private long loadFolderId(long noteId) {
        if (noteId <= 0) {
            return 0;
        }
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(Notes.CONTENT_NOTE_URI,
                    new String[] { NoteColumns.PARENT_ID },
                    NoteColumns.ID + "=?",
                    new String[] { String.valueOf(noteId) }, null);
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getLong(0);
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return 0;
    }

    private int errorMessage(Error error) {
        switch (error) {
            case EMPTY_CONTENT:
                return R.string.summary_error_empty_content;
            case NOT_CONFIGURED:
                return R.string.summary_error_not_configured;
            case TIMEOUT:
                return R.string.summary_error_timeout;
            case NETWORK:
                return R.string.summary_error_network;
            case HTTP_ERROR:
                return R.string.summary_error_http;
            case INVALID_JSON:
                return R.string.summary_error_invalid_json;
            case EMPTY_RESPONSE:
                return R.string.summary_error_empty_response;
            default:
                return R.string.summary_error_unknown;
        }
    }
}
