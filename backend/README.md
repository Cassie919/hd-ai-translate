# AI Novel Translate 项目介绍

## 一、项目概述

本项目是一个基于 **Spring AI + 多模态大模型（qwen4-35b-a3b）** 的 AI 小说翻译工具后端服务，旨在为英文小说/文本提供智能翻译，并在翻译基础上延伸出英语学习辅助能力（意群划分、词性还原、单词推送墨墨背单词等）。

翻译与意群划分均**直接由多模态大模型完成**：图片/PDF 由模型识别转文字，分段、译文、意群的输出结构全部由本地提示词约束，代码不再手写文档解析、章节识别、分块与格式对齐等业务规则。

- **项目名称**：AI Novel Translate
- **GroupId / ArtifactId**：`com.hd` / `ai-translate`
- **版本**：1.0.0
- **技术栈**：Java 21 + Spring Boot 3.2.0 + Spring AI 1.0.0

## 二、技术栈

| 类别 | 技术 |
| --- | --- |
| 语言 / 框架 | Java 21、Spring Boot 3.2.0 |
| AI | Spring AI、Maas 多模态生成端点（`qwen4-35b-a3b`） |
| 数据库 | MySQL（Spring Data JPA） |
| 缓存 / 对话记忆 | Redis（Redisson）、Spring AI Redis Memory |
| 提示词 | 本地文件（`src/main/resources/prompts/*.txt`） |
| 其他 | Lombok、Jackson |

## 三、核心功能模块

### 1. 翻译模块（`translate`）
无状态、无会话：接收文本或图片/PDF 的 data URI，直接交给多模态大模型翻译，输出结构由提示词约束。

- **文件翻译（`/api/translate`）**：接收图片或 PDF 的 data URI（`{"fileData": "data:..."}`），由模型识别文字并逐条翻译，返回 `[{index, en, cn}]`。目前支持图片与 PDF（模型仅支持 PDF 文件输入，不支持 docx）。
- **纯文本翻译（`/api/translate/text`）**：直接翻译用户传入的文本。
- **词性还原（`/api/word/lemmatize`）**：结合大模型将单词还原为原型（如 `running -> run`）。
- **提示词**：`translate.txt`、`lemmatize.txt`，放在 `src/main/resources/prompts/`，调整翻译风格只需改提示词文件。

### 2. 意群划分模块（`phraseChunk`）
对英文文本（翻译结果或纯文本）进行意群切分，辅助英语阅读，与翻译模块相互独立，可串行或并行调用。输出 `[{index, en, cn, chunks}]` 由 `phrase-chunk.txt` 约束。

### 3. 墨墨背单词推送模块（`maiMemo`）
将单词推送到「墨墨背单词」云词本，支持例句与中文翻译。

- 设置 / 查询墨墨 API Token
- 创建云词本、追加单词（自动去重）
- 为单词添加例句及中文翻译

### 4. AI 对话模块（`chat`）
基于 Spring AI ChatClient 的多轮对话，支持对话记忆（Redis 持久化），可挂载英语学习 Skill 与工具集。

### 5. AI 工具集（`tools`）
将功能封装为 AI Tool，供大模型在对话中主动调用：

| 工具 | 说明 |
| --- | --- |
| `TranslationTool` | 翻译 |
| `PhraseChunkTool` | 意群划分 |
| `MaiMemoTool` | 墨墨单词推送 |

所有工具通过 `ToolRegistration` 统一注册，并附加日志回调（`LoggingToolCallback`）。

### 6. 通用模块（`common`）
- 用户标识（`UserContext`）、用户拦截器（`UserInterceptor`）、Web MVC 配置。
- 动态 AI 模型解析（`DynamicAiModelService`）：个人配置优先、全局默认兜底。
- Maas 多模态调用（`MaasChatService` / `MaasChatModel`）：统一封装文本、图片、PDF part 与 JSON 反序列化。

## 四、目录结构

```
src/main/java/com/hd/ai/
├── translate/          # 核心翻译（controller/service/dto）
├── phraseChunk/        # 意群划分（controller/service/dto）
├── chat/               # AI 对话（controller/app/memory/dto）
├── maiMemo/            # 墨墨背单词推送（controller/service/repository/entity/dto）
├── tools/              # AI 工具集
├── skill/              # 英语学习 Skill
├── common/             # 通用（实体、拦截器、AI 模型与 Maas 调用）
└── translate/AiTranslateApplication.java   # 启动类

src/main/resources/
├── application.yml         # 主配置
├── application-local.yml   # 本地配置
├── application-prod.yml    # 生产配置
├── prompts/                # 本地提示词模板（translate / phrase-chunk / lemmatize）
└── logback-spring.xml      # 日志配置
```

## 五、核心配置说明

- **服务端口**：`8124`
- **MySQL**：`jdbc:mysql://localhost:3306/novel_translate`
- **Redis**：`redis://localhost:6379`（对话记忆）
- **Maas 多模态端点**：`https://cn-beijing.maas.qianwenaiapi.com/api/v1/services/aigc/multimodal-generation/generation`
- **默认模型**：`qwen4-35b-a3b`（可在用户个人配置中覆盖 api-key / model）
- **墨墨 API**：`https://open.maimemo.com/open/api/v1`
- **提示词**：`src/main/resources/prompts/*.txt`，支持 `{content}` / `{words}` 占位符

## 六、主要接口一览

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/translate` | 多模态翻译图片/PDF（`{"fileData": "data:..."}`） |
| POST | `/api/translate/text` | 翻译纯文本（`{"content": "..."}`） |
| POST | `/api/word/lemmatize` | 词性还原 |
| GET | `/api/user/info` | 获取当前用户标识 |
| POST | `/api/phrase-chunk` | 意群划分（翻译结果） |
| POST | `/api/phrase-chunk/text` | 意群划分（纯文本） |
| POST | `/api/maiMemo/set-token` | 设置墨墨 Token |
| POST | `/api/maiMemo/create-notepad` | 创建云词本 |
| POST | `/api/maiMemo/add-words` | 追加单词 |
| POST | `/api/maiMemo/add-sentence` | 添加例句 |
| POST | `/api/maiMemo/push` | 推送单词和例句 |
| POST | `/api/chat/create` | 创建对话会话 |
| POST | `/api/chat/do-chat` | AI 对话 |
| GET | `/api/chat/history` | 查询对话历史 |
| GET | `/api/chat/list` | 查询所有会话 ID |
| GET | `/api/ai-config` | 查询当前生效的 AI 配置 |
| PUT | `/api/ai-config` | 保存个人 AI 配置 |
| DELETE | `/api/ai-config` | 删除个人 AI 配置 |
| GET | `/api/ai-config/test` | 测试模型连通性 |

## 七、启动方式

```bash
# 需先启动 MySQL、Redis

# 本地启动（使用 application-local.yml 配置）
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

项目也提供了 `Dockerfile` 与 `docker-compose.yml`，支持容器化部署。
