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
 * M07（结构化便签模板中心）的数据模型：一个模板 = 名称 + 正文骨架。
 *
 * <p>不可变值对象。内置模板与自定义模板共用同一结构，区别只在 {@link #builtIn}：
 * 内置模板只读，不允许删除/覆盖；自定义模板可增、改、删。</p>
 */
public final class NoteTemplate {

    /** 模板名，同时作为列表里的展示标题。 */
    public final String name;

    /** 模板正文骨架（含占位标题/分节符），选中后直接作为新便签的初始内容。 */
    public final String body;

    /** 是否为内置模板（true=只读，false=用户自定义，可增改删）。 */
    public final boolean builtIn;

    public NoteTemplate(String name, String body, boolean builtIn) {
        this.name = name;
        this.body = body;
        this.builtIn = builtIn;
    }

    public NoteTemplate withBody(String newBody) {
        return new NoteTemplate(name, newBody, builtIn);
    }

    @Override
    public String toString() {
        return name;
    }
}
