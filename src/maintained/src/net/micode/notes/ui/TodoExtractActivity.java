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
import android.content.DialogInterface;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import net.micode.notes.R;
import net.micode.notes.tool.AiClient;
import net.micode.notes.tool.AiConfig;
import net.micode.notes.tool.AiSettings;
import net.micode.notes.tool.MockTodoTransport;
import net.micode.notes.tool.TodoItem;
import net.micode.notes.tool.TodoParser;
import net.micode.notes.tool.TodoPrompt;

import java.util.ArrayList;
import java.util.List;

/**
 * M04：AI 待办提取结果页。
 *
 * <p>职责边界：本页只负责“拿到正文 → 展示提取结果 → 用户编辑/删除 → 确认生成清单文本”，
 * 不直接写数据库。确认后把清单文本通过 {@link #EXTRA_CHECKLIST_TEXT} 返回给
 * {@link NoteEditActivity}，由编辑页套用原有清单模式并走原有保存流程，因此本页不会绕开
 * WorkingNote 的保存逻辑。
 *
 * <p>生命周期：由编辑页以 startActivityForResult 打开，只接收一份正文快照；页面退出即结束，
 * 不持有便签对象。
 *
 * <p>边界条件：正文为空、未提取到待办、AI 未配置、请求超时、返回空响应或无效 JSON 时，
 * 只在状态栏给出提示，不崩溃；没有待办时“生成清单”按钮不可用。
 */
public class TodoExtractActivity extends Activity implements OnClickListener,
        AdapterView.OnItemClickListener, AdapterView.OnItemLongClickListener {

    /** Intent 中传递便签 id 的键，值为 long；当前仅用于后续定位便签。 */
    public static final String EXTRA_NOTE_ID = "todo_note_id";

    /** Intent 中传递便签正文快照的键，值为 String。 */
    public static final String EXTRA_NOTE_CONTENT = "todo_note_content";

    /** 返回给编辑页的清单文本，每行形如“□ 任务内容”。 */
    public static final String EXTRA_CHECKLIST_TEXT = "todo_checklist_text";

    /** 与 NoteEditActivity.TAG_UNCHECKED 保持一致：清单未完成前缀。 */
    private static final String CHECKLIST_UNCHECKED = String.valueOf('\u25A1');

    private final List<TodoItem> mTodoItems = new ArrayList<TodoItem>();

    private TodoAdapter mAdapter;

    private TextView mStatusView;

    private ListView mListView;

    private Button mConfirmButton;

    private long mNoteId;

    /** 当前正在执行的提取任务，用于防止重复请求并在页面销毁时取消。 */
    private ExtractionTask mTask;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_todo_extract);
        setTitle(R.string.todo_title);

        mStatusView = (TextView) findViewById(R.id.tv_todo_status);
        mListView = (ListView) findViewById(R.id.lv_todo_items);
        mConfirmButton = (Button) findViewById(R.id.btn_todo_confirm);
        findViewById(R.id.btn_todo_cancel).setOnClickListener(this);
        mConfirmButton.setOnClickListener(this);
        mListView.setOnItemClickListener(this);
        mListView.setOnItemLongClickListener(this);

        mAdapter = new TodoAdapter();
        mListView.setAdapter(mAdapter);

        mNoteId = getIntent().getLongExtra(EXTRA_NOTE_ID, -1);
        String noteContent = getIntent().getStringExtra(EXTRA_NOTE_CONTENT);
        if (TextUtils.isEmpty(noteContent)) {
            showStatus(getString(R.string.todo_note_empty));
            updateConfirmState();
            return;
        }
        startExtraction(noteContent);
    }

    /**
     * 发起一次待办提取。
     *
     * <p>调用约束：成员 2 的 {@code AiClient.call(...)} 是同步方法，必须放到后台线程执行，
     * 因此这里交给 AsyncTask 承担线程切换，与 M03 的 NoteSummaryActivity 保持一致。运行中
     * 再次调用直接返回，避免重复请求。
     */
    private void startExtraction(String noteContent) {
        if (mTask != null && mTask.getStatus() == AsyncTask.Status.RUNNING) {
            return;
        }
        showStatus(getString(R.string.todo_status_loading));
        mConfirmButton.setEnabled(false);
        mTask = new ExtractionTask();
        mTask.execute(noteContent);
    }

    /**
     * 后台执行“加载配置 → 调用公共 AI 服务 → 解析待办”，结果回到主线程展示。
     *
     * <p>线程约束：doInBackground 内不触碰任何 View；配置与网络调用都在这里完成。
     */
    private final class ExtractionTask extends AsyncTask<String, Void, ExtractionResult> {

        @Override
        protected ExtractionResult doInBackground(String... params) {
            AiConfig config = AiSettings.load(getApplicationContext());
            // 未配置真实服务时使用 M04 自己的 Mock 传输层，避免拿到 M03 的摘要样例。
            AiClient client = config.isMockMode()
                    ? new AiClient(new MockTodoTransport()) : new AiClient();
            AiClient.AiResponse response = client.call(config, new AiClient.AiRequest(
                    TodoPrompt.SYSTEM_PROMPT, TodoPrompt.buildUserPrompt(params[0])));
            if (!response.isSuccess()) {
                // 失败响应中的 text 恒为空，直接按错误码提示，不再尝试解析。
                return ExtractionResult.aiFailure(response.error, response.detail);
            }
            return ExtractionResult.parsed(TodoParser.parse(response.text));
        }

        @Override
        protected void onPostExecute(ExtractionResult result) {
            mTask = null;
            if (isFinishing()) {
                return;
            }
            if (result.aiError != null) {
                showError(result.aiError, result.detail);
                updateConfirmState();
                return;
            }
            TodoParser.Result parsed = result.parseResult;
            if (!parsed.isSuccess()) {
                showStatus(getString(parsed.error == TodoParser.Error.EMPTY_RESPONSE
                        ? R.string.todo_error_empty_response
                        : R.string.todo_error_invalid_response));
                updateConfirmState();
                return;
            }
            onExtractionFinished(parsed.items);
        }

        @Override
        protected void onCancelled() {
            mTask = null;
            if (isFinishing()) {
                return;
            }
            updateConfirmState();
            if (mTodoItems.isEmpty()) {
                showStatus(getString(R.string.todo_status_empty));
            }
        }
    }

    /**
     * 后台任务返回值：要么携带 AI 层错误，要么携带解析结果，二者互斥。
     */
    private static final class ExtractionResult {

        final AiClient.Error aiError;

        final String detail;

        final TodoParser.Result parseResult;

        private ExtractionResult(AiClient.Error aiError, String detail,
                TodoParser.Result parseResult) {
            this.aiError = aiError;
            this.detail = detail;
            this.parseResult = parseResult;
        }

        static ExtractionResult aiFailure(AiClient.Error error, String detail) {
            return new ExtractionResult(error, detail, null);
        }

        static ExtractionResult parsed(TodoParser.Result result) {
            return new ExtractionResult(null, "", result);
        }
    }

    /**
     * 把公共 AI 服务的错误码映射成界面提示；detail 仅用于显示 HTTP 状态等诊断信息。
     */
    private void showError(AiClient.Error error, String detail) {
        int resId;
        switch (error) {
            case NOT_CONFIGURED:
                resId = R.string.todo_error_not_configured;
                break;
            case TIMEOUT:
                resId = R.string.todo_error_timeout;
                break;
            case NETWORK:
                resId = R.string.todo_error_network;
                break;
            case HTTP_ERROR:
                resId = R.string.todo_error_http;
                break;
            case EMPTY_CONTENT:
            case EMPTY_RESPONSE:
                resId = R.string.todo_error_empty_response;
                break;
            case INVALID_JSON:
                resId = R.string.todo_error_invalid_response;
                break;
            default:
                resId = R.string.todo_error_unknown;
                break;
        }
        String message = getString(resId);
        if (!TextUtils.isEmpty(detail)) {
            message = message + "\n" + detail;
        }
        showStatus(message);
    }

    @Override
    protected void onDestroy() {
        if (mTask != null) {
            mTask.cancel(true);
            mTask = null;
        }
        super.onDestroy();
    }

    /**
     * 提取结束后的统一入口：刷新列表、状态栏和“生成清单”按钮的可用状态。
     *
     * <p>items 为空表示没有识别到待办，属于正常结果，不是错误。
     */
    private void onExtractionFinished(List<TodoItem> items) {
        mTodoItems.clear();
        if (items != null) {
            mTodoItems.addAll(items);
        }
        mAdapter.notifyDataSetChanged();
        updateConfirmState();
        if (mTodoItems.isEmpty()) {
            showStatus(getString(R.string.todo_status_empty));
        } else {
            mStatusView.setVisibility(View.GONE);
        }
    }

    @Override
    public void onClick(View view) {
        switch (view.getId()) {
            case R.id.btn_todo_cancel:
                setResult(RESULT_CANCELED);
                finish();
                break;
            case R.id.btn_todo_confirm:
                confirmChecklist();
                break;
            default:
                break;
        }
    }

    @Override
    public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
        showEditDialog(position);
    }

    @Override
    public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
        confirmDelete(position);
        return true;
    }

    /**
     * 弹出编辑对话框，允许修改标题、日期和优先级。
     *
     * <p>只在点击“确定”且标题非空时写回 mTodoItems；取消或标题为空都不修改原待办，也不
     * 重新调用 AI。日期与优先级留空表示“未指定”，由 TodoItem 统一归一化为 null。
     */
    private void showEditDialog(final int position) {
        if (position < 0 || position >= mTodoItems.size()) {
            return;
        }
        final TodoItem item = mTodoItems.get(position);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(padding, padding, padding, padding);

        final EditText titleInput = createInput(container, R.string.todo_edit_title_hint,
                item.getTitle());
        final EditText dateInput = createInput(container, R.string.todo_edit_date_hint,
                item.getDate());
        final EditText priorityInput = createInput(container, R.string.todo_edit_priority_hint,
                item.getPriority());

        new AlertDialog.Builder(this)
                .setTitle(R.string.todo_edit_dialog_title)
                .setView(container)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        String title = titleInput.getText().toString().trim();
                        if (title.length() == 0) {
                            Toast.makeText(TodoExtractActivity.this,
                                    R.string.todo_edit_title_required, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        item.setTitle(title);
                        item.setDate(dateInput.getText().toString());
                        item.setPriority(priorityInput.getText().toString());
                        mAdapter.notifyDataSetChanged();
                        updateConfirmState();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** 创建一个单行输入框并加入容器，供编辑对话框复用。 */
    private EditText createInput(LinearLayout container, int hintResId, String value) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(hintResId);
        input.setText(value == null ? "" : value);
        container.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return input;
    }

    /**
     * 删除确认：只影响本次提取结果，不触碰便签数据。
     */
    private void confirmDelete(final int position) {
        if (position < 0 || position >= mTodoItems.size()) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.todo_delete_title)
                .setMessage(R.string.todo_delete_message)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        mTodoItems.remove(position);
                        mAdapter.notifyDataSetChanged();
                        updateConfirmState();
                        if (mTodoItems.isEmpty()) {
                            showStatus(getString(R.string.todo_status_empty));
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * 把当前待办列表拼成清单文本并返回给编辑页。
     *
     * <p>输出格式与原有清单模式一致：每行“□ 任务内容”，完成状态先全部置为未完成，
     * 由用户在编辑页自行勾选。
     */
    private void confirmChecklist() {
        String checklist = buildChecklistText();
        if (TextUtils.isEmpty(checklist)) {
            showStatus(getString(R.string.todo_status_empty));
            return;
        }
        Intent data = new Intent();
        data.putExtra(EXTRA_CHECKLIST_TEXT, checklist);
        setResult(RESULT_OK, data);
        finish();
    }

    /**
     * 按原有清单格式拼装文本，跳过标题为空的条目。
     */
    private String buildChecklistText() {
        StringBuilder builder = new StringBuilder();
        for (TodoItem item : mTodoItems) {
            if (!TodoParser.isValid(item)) {
                continue;
            }
            builder.append(CHECKLIST_UNCHECKED).append(' ')
                    .append(item.getTitle().trim()).append('\n');
        }
        return builder.toString();
    }

    private void updateConfirmState() {
        mConfirmButton.setEnabled(!mTodoItems.isEmpty());
    }

    private void showStatus(String status) {
        mStatusView.setText(status);
        mStatusView.setVisibility(View.VISIBLE);
    }

    /**
     * 提取结果列表适配器：标题用 text1，日期与优先级用 text2；未指定时显示统一文案。
     */
    private class TodoAdapter extends BaseAdapter {

        public int getCount() {
            return mTodoItems.size();
        }

        public Object getItem(int position) {
            return mTodoItems.get(position);
        }

        public long getItemId(int position) {
            return position;
        }

        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = getLayoutInflater().inflate(android.R.layout.simple_list_item_2, parent,
                        false);
            }
            TodoItem item = mTodoItems.get(position);
            TextView titleView = (TextView) view.findViewById(android.R.id.text1);
            TextView detailView = (TextView) view.findViewById(android.R.id.text2);
            titleView.setText(item.getTitle());
            detailView.setText(getString(R.string.todo_item_detail,
                    item.getDate() == null ? getString(R.string.todo_unspecified) : item.getDate(),
                    item.getPriority() == null ? getString(R.string.todo_unspecified)
                            : item.getPriority()));
            return view;
        }
    }
}
