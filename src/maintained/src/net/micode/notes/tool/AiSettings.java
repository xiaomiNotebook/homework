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

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import android.content.Context;

/**
 * AI 配置读取，按优先级：
 * <ol>
 *   <li>APK 内置的 assets/ai.properties：改项目里的文件后点 Run 即生效，免 push；</li>
 *   <li>内置配置未填 Key（仍是占位符）时，回退到应用私有目录的 ai.properties，
 *       原有 adb push 流程完全兼容；</li>
 *   <li>两者都没有则进入 {@link AiConfig#mock()}，保证无外发数据。</li>
 * </ol>
 *
 * <p>内置配置文件路径：{@code src/maintained/assets/ai.properties}。
 */
public final class AiSettings {

    private static final String FILE_NAME = "ai.properties";
    private static final String ASSET_NAME = "ai.properties";

    private AiSettings() {
    }

    public static String configPath(Context context) {
        return new File(context.getFilesDir(), FILE_NAME).getAbsolutePath();
    }

    /** 读取配置；任何异常都安全回落到 mock 模式。 */
    public static AiConfig load(Context context) {
        // 1) APK 内置配置优先：改项目里的 assets 文件后点 Run 即生效
        AiConfig bundled = null;
        try {
            bundled = readConfig(context.getAssets().open(ASSET_NAME));
        } catch (IOException e) {
            // 没有内置配置文件，继续尝试设备上的文件
        }
        if (bundled != null && !bundled.isMockMode()) {
            return bundled;
        }
        // 2) 内置 Key 仍是占位符时，回退到设备私有目录（兼容原 push 流程）
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (file.exists() && file.isFile()) {
            try {
                AiConfig config = readConfig(new FileInputStream(file));
                if (config != null) {
                    return config;
                }
            } catch (IOException e) {
                // 读失败则继续兜底
            }
        }
        // 3) 安全兜底
        return bundled != null ? bundled : AiConfig.mock();
    }

    /** 解析配置流；占位符未替换时视为未配置。 */
    private static AiConfig readConfig(InputStream stream) {
        if (stream == null) {
            return null;
        }
        Properties properties = new Properties();
        try {
            properties.load(stream);
            AiConfig config = AiConfig.fromProperties(properties);
            if (config.getApiKey().contains("<<")) {
                return AiConfig.mock();
            }
            return config;
        } catch (IOException e) {
            return null;
        } finally {
            try {
                stream.close();
            } catch (IOException ignored) {
                // 关闭失败不影响已读出的配置
            }
        }
    }
}
