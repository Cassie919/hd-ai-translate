<template>
  <div class="workflow-layout">
    <!-- 顶部导航 -->
    <header class="top-nav">
      <div class="nav-left">
        <router-link to="/" class="back-link">← 返回首页</router-link>
        <h1 class="app-title">翻译工作流</h1>
      </div>
      <div class="nav-actions">
        <el-button class="nav-btn" @click="handleConfig">配置</el-button>
        <el-button class="nav-btn" @click="handleUser">用户</el-button>
      </div>
    </header>

    <div class="workflow-body">
      <el-splitter style="height: 100%;">
        <!-- 左侧栏 -->
        <el-splitter-panel :size="260" :min="200">
          <aside class="sidebar">
            <div class="sidebar-actions">
              <el-button class="new-task-btn" @click="openMaterialDialog">
                <span class="btn-icon">+</span>
                选择材料
              </el-button>
            </div>

            <div v-if="documentName" class="document-section">
              <div class="section-title">当前材料</div>
              <div class="document-name" :title="documentName">{{ documentName }}</div>
              <div class="document-preview">{{ materialPreview }}</div>
            </div>
          </aside>
        </el-splitter-panel>

        <!-- 右侧主内容区 -->
        <el-splitter-panel>
          <main class="main-content">
            <!-- 步骤条 -->
            <div class="step-bar">
              <template v-for="(step, index) in steps" :key="step">
                <div
                  class="step-item"
                  :class="{
                    'is-active': currentStep === index,
                    'is-done': index < currentStep,
                    'is-disabled': index === 1 && translating
                  }"
                  @click="selectStep(index)"
                >
                  {{ step }}
                </div>
                <span
                  v-if="index < steps.length - 1"
                  class="step-arrow"
                  :class="{ 'is-done': index < currentStep }"
                >→</span>
              </template>
            </div>

            <!-- 步骤内容区 -->
            <div class="step-content">
              <div v-show="currentStep === 0" class="step-panel">
                <div v-if="materialText" class="material-content">
                  <h2 class="material-content-title">中文原文</h2>
                  <div class="material-content-body">{{ materialText }}</div>
                </div>
                <div v-else-if="materialFileData && isImageFile" class="material-content">
                  <h2 class="material-content-title">{{ documentName }}</h2>
                  <img class="material-image" :src="materialFileData" :alt="documentName" />
                </div>
                <div v-else-if="materialFileData" class="material-content">
                  <h2 class="material-content-title">{{ documentName }}</h2>
                  <div class="material-content-body">PDF 文档已就绪，点击「翻译」开始识别并翻译</div>
                </div>
                <div v-else class="panel-placeholder">
                  <div class="placeholder-icon">📄</div>
                  <h2>材料</h2>
                  <p>请点击「选择材料」，输入中文文本或上传图片 / PDF</p>
                </div>
              </div>

              <div v-show="currentStep === 1" class="step-panel">
                <div v-if="translating" class="material-loading">
                  <el-skeleton :rows="8" animated />
                </div>
                <div v-else-if="translateItems.length > 0" class="result-card">
                  <div v-for="item in translateItems" :key="item.index" class="result-item">
                    <div class="result-en">
                      <template v-for="(token, ti) in tokenize(item.en)" :key="ti">
                        <span
                          v-if="token.type === 'word'"
                          class="word"
                          :class="{ 'is-marked': markedWords.has(token.value.toLowerCase()) }"
                          @click="toggleWord(token.value)"
                        >{{ token.value }}</span>
                        <template v-else>{{ token.value }}</template>
                      </template>
                    </div>
                    <div class="result-cn">{{ item.cn }}</div>
                  </div>
                </div>
                <div v-else class="panel-placeholder">
                  <div class="placeholder-icon">🌐</div>
                  <h2>翻译</h2>
                  <p>请先选择材料，点击"翻译"后在此展示翻译结果</p>
                </div>
              </div>

              <div v-show="currentStep === 2" class="step-panel">
                <div v-if="translateItems.length > 0" class="result-card">
                  <div v-for="item in translateItems" :key="item.index" class="result-item">
                    <div class="result-en">
                      <template v-if="item.chunks && item.chunks.length > 0">
                        <template v-for="(chunk, ci) in item.chunks" :key="ci">
                          <span v-if="ci > 0" class="chunk-separator"> | </span>
                          <template v-for="(token, ti) in tokenize(chunk)" :key="ti">
                            <span
                              v-if="token.type === 'word'"
                              class="word"
                              :class="{ 'is-marked': markedWords.has(token.value.toLowerCase()) }"
                              @click="toggleWord(token.value)"
                            >{{ token.value }}</span>
                            <template v-else>{{ token.value }}</template>
                          </template>
                        </template>
                      </template>
                      <template v-else>
                        <template v-for="(token, ti) in tokenize(item.en)" :key="ti">
                          <span
                            v-if="token.type === 'word'"
                            class="word"
                            :class="{ 'is-marked': markedWords.has(token.value.toLowerCase()) }"
                            @click="toggleWord(token.value)"
                          >{{ token.value }}</span>
                          <template v-else>{{ token.value }}</template>
                        </template>
                      </template>
                    </div>
                    <div class="result-cn">{{ item.cn }}</div>
                  </div>
                </div>
                <div v-else class="panel-placeholder">
                  <div class="placeholder-icon">✂️</div>
                  <h2>意群</h2>
                  <p>翻译完成后在此展示意群切分结果</p>
                </div>
              </div>

              <div v-show="currentStep === 3" class="step-panel">
                <div v-if="markedWords.size > 0" class="result-card">
                  <div class="word-header">
                    <span class="word-count">
                      已标记 {{ displayMarkedWords.length }} 个生词
                      <span v-if="lemmatizing" class="lemmatizing-hint">还原词性中...</span>
                    </span>
                    <el-button class="clear-word-btn" size="small" @click="clearMarkedWords">清空</el-button>
                  </div>
                  <div class="word-list">
                    <span
                      v-for="word in displayMarkedWords"
                      :key="word"
                      class="marked-word"
                      :title="lemmaWordTip(word)"
                      @click="toggleWordByLemma(word)"
                    >
                      {{ word }}
                      <span class="remove-icon">×</span>
                    </span>
                  </div>

                  <!-- 例句与例句译文（取单词所在的原始译文句子） -->
                  <div class="word-examples">
                    <div class="examples-section-title">例句与译文</div>
                    <div v-if="wordExamples.length > 0" class="example-list">
                      <div
                        v-for="example in wordExamples"
                        :key="example.word"
                        class="example-item"
                      >
                        <div class="example-word">{{ example.word }}</div>
                        <div class="example-sentence">
                          <template v-for="(token, ti) in tokenize(example.sentence)" :key="ti">
                            <span
                              v-if="token.type === 'word' && token.value.toLowerCase() === example.word.toLowerCase()"
                              class="hit"
                            >{{ token.value }}</span>
                            <template v-else>{{ token.value }}</template>
                          </template>
                        </div>
                        <div class="example-translation">{{ example.translation }}</div>
                      </div>
                    </div>
                    <div v-else class="examples-empty">暂未匹配到例句</div>
                    <div v-if="wordExamplesNotFound.length > 0" class="examples-notfound">
                      未在译文中找到例句：{{ wordExamplesNotFound.join('、') }}
                    </div>
                  </div>
                </div>
                <div v-else class="panel-placeholder">
                  <div class="placeholder-icon">📖</div>
                  <h2>单词</h2>
                  <p>在翻译 / 意群中点击英文单词即可标记生词</p>
                </div>
              </div>

              <div v-show="currentStep === 4" class="step-panel">
                <div v-if="momoTokenSet === false" class="momo-token-warning">
                  尚未配置墨墨 Token，请点击右上角「配置」填写后再推送。
                </div>
                <div v-if="sortedMarkedWords.length > 0" class="result-card">
                  <div class="word-header">
                    <span class="word-count">
                      已标记 {{ displayMarkedWords.length }} 个生词
                      <span v-if="lemmatizing" class="lemmatizing-hint">还原词性中...</span>
                    </span>
                    <span class="momo-hint">推送到墨墨</span>
                  </div>

                  <div class="word-list">
                    <span
                      v-for="word in displayMarkedWords"
                      :key="word"
                      class="marked-word is-static"
                      :title="lemmaWordTip(word)"
                    >{{ word }}</span>
                  </div>

                  <div class="momo-actions">
                    <el-button
                      class="momo-btn"
                      :loading="pushingWords"
                      :disabled="pushingWordsAndExamples"
                      @click="pushWordsOnly"
                    >仅推送单词</el-button>
                    <el-button
                      class="momo-btn momo-btn-primary"
                      type="primary"
                      :loading="pushingWordsAndExamples"
                      :disabled="pushingWords"
                      @click="pushWordsAndExamples"
                    >推送单词和例句</el-button>
                  </div>

                  <div
                    v-if="momoResult"
                    class="momo-result"
                    :class="momoResult.success ? 'is-success' : 'is-error'"
                  >
                    <div class="momo-result-title">{{ momoResult.message }}</div>
                    <div v-if="momoResult.uniqueWords.length > 0" class="momo-result-line">
                      新增单词（{{ momoResult.uniqueWords.length }}）：{{ momoResult.uniqueWords.join('、') }}
                    </div>
                    <div v-if="momoResult.duplicateWords.length > 0" class="momo-result-line">
                      已存在（{{ momoResult.duplicateWords.length }}）：{{ momoResult.duplicateWords.join('、') }}
                    </div>
                    <div v-if="momoResult.sentenceSummary" class="momo-result-line">
                      例句：成功 {{ momoResult.sentenceSummary.success }} / 共 {{ momoResult.sentenceSummary.total }}
                      <template v-if="momoResult.sentenceSummary.fail > 0">
                        ，失败 {{ momoResult.sentenceSummary.fail }}
                      </template>
                    </div>
                  </div>
                </div>
                <div v-else class="panel-placeholder">
                  <div class="placeholder-icon">📮</div>
                  <h2>墨墨</h2>
                  <p>请先在"单词"步骤标记生词，再推送到墨墨</p>
                </div>
              </div>
            </div>
          </main>
        </el-splitter-panel>
      </el-splitter>
    </div>

    <!-- 选择材料弹窗：粘贴中文文本或上传图片 / PDF -->
    <el-dialog
      v-model="showUploadDialog"
      title="选择材料"
      width="520px"
      :close-on-click-modal="false"
      @closed="handleDialogClosed"
    >
      <div class="upload-dialog-body">
        <el-radio-group v-model="materialMode" class="material-mode-group">
          <el-radio-button value="text">输入文本</el-radio-button>
          <el-radio-button value="file">上传图片 / PDF</el-radio-button>
        </el-radio-group>

        <template v-if="materialMode === 'text'">
          <el-input
            v-model="inputMaterialText"
            type="textarea"
            :rows="8"
            placeholder="在此粘贴待翻译的中文内容..."
            class="material-dialog-textarea"
          />
        </template>
        <template v-else>
          <el-upload
            class="upload-area"
            :auto-upload="false"
            :show-file-list="false"
            accept=".pdf,image/*"
            :on-change="handleFileChange"
          >
            <el-button class="upload-select-btn">选择文件</el-button>
          </el-upload>
          <div v-if="selectedFile" class="selected-file">
            <span class="selected-file-icon">📄</span>
            <span class="selected-file-name" :title="selectedFile.name">{{ selectedFile.name }}</span>
          </div>
          <div v-else class="selected-file-empty">尚未选择文件</div>
        </template>
      </div>

      <template #footer>
        <el-button class="dialog-btn" @click="handleUploadCancel">取消</el-button>
        <el-button class="dialog-btn dialog-btn-primary" type="primary" :loading="uploading" @click="handleUploadConfirm">确定</el-button>
      </template>
    </el-dialog>

    <!-- 配置弹窗：模型配置 + 墨墨 Token -->
    <el-dialog
      v-model="showConfigDialog"
      title="配置"
      width="440px"
      :close-on-click-modal="false"
    >
      <div class="config-dialog-body">
        <!-- 模型配置（个人优先，未配置时回落全局默认） -->
        <div class="config-section-title">模型配置</div>
        <div v-if="aiConfig && !aiKeyEditing" class="config-status-row">
          <span class="config-field-label">API Key</span>
          <span class="config-status-value">{{ aiConfig.apiKey || '未配置' }}</span>
          <el-tag size="small" :type="aiConfig.personal ? 'success' : 'info'">
            {{ aiConfig.personal ? '个人配置' : '全局默认' }}
          </el-tag>
          <el-button link type="primary" class="config-reset-btn" @click="handleResetAiKey">重新设置</el-button>
        </div>
        <template v-else>
          <div class="config-field-label">API Key</div>
          <el-input
            v-model="aiApiKey"
            type="password"
            show-password
            clearable
            placeholder="请输入个人模型 API Key（留空保持不变）"
          />
        </template>
        <div class="config-field-label">Model</div>
        <el-input v-model="aiModel" clearable placeholder="如 gpt-4o-mini（留空保持不变）" />
        <p class="config-hint">
          个人模型配置仅本人生效，未配置时使用全局默认。API Key 出于安全只回显脱敏值，修改时重新输入即可。
        </p>
        <div v-if="aiConfig && aiConfig.personal" class="config-reset-default">
          <el-button link type="danger" :loading="savingAiConfig" @click="handleDeleteAiConfig">恢复全局默认配置</el-button>
        </div>
        <div class="config-divider"></div>

        <!-- 墨墨 Token：已配置且非编辑态：只读展示，出于安全不回显明文 -->
        <div v-if="tokenConfigured && !tokenEditing" class="config-status-row">
          <span class="config-field-label">墨墨 API Token</span>
          <span class="config-status-value">已配置 ••••••••</span>
          <el-button link type="primary" class="config-reset-btn" @click="handleResetToken">重新设置</el-button>
        </div>
        <template v-else>
          <div class="config-field-label">墨墨 API Token</div>
          <el-input
            v-model="momoToken"
            type="password"
            show-password
            clearable
            :placeholder="tokenConfigured ? '请输入新的墨墨 API Token' : '请输入墨墨 API Token'"
            @keyup.enter="handleConfigConfirm"
          />
        </template>
        <p class="config-hint">
          <template v-if="tokenConfigured && !tokenEditing">
            当前已配置 Token（出于安全考虑不回显明文）。如需更换，请点击「重新设置」。
          </template>
          <template v-else>
            获取方式：墨墨背单词 App → 我的 → 更多设置 → 实验功能 → 开放 API。
            保存时会自动校验 Token 有效性。
          </template>
        </p>
      </div>

      <template #footer>
        <el-button class="dialog-btn" @click="handleConfigCancel">取消</el-button>
        <el-button
          class="dialog-btn dialog-btn-primary"
          type="primary"
          :loading="savingToken || savingAiConfig"
          @click="handleConfigConfirm"
        >保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import axios from 'axios'
import { translateText, translateFile, lemmatizeWords, addMaiMemoWords, pushMaiMemo, setMaiMemoToken, getMaiMemoTokenStatus, getAiConfig, saveAiConfig, deleteAiConfig } from '@/utils/api'

// 步骤定义
const steps = ['材料', '翻译', '意群', '单词', '墨墨']
const currentStep = ref(0)

// 当前材料：中文文本或图片/PDF 的 data URI
const materialText = ref('')
const materialFileData = ref('')
const documentName = ref('')
const isImageFile = computed(() => !!materialFileData.value && !materialFileData.value.startsWith('data:application/pdf'))
const materialPreview = computed(() => {
  if (materialText.value) {
    const t = materialText.value.trim()
    return t.length > 80 ? t.slice(0, 80) + '…' : t
  }
  return materialFileData.value ? '图片 / PDF 文件' : ''
})

// 翻译结果（含意群 chunks，由翻译接口一并返回）
const translating = ref(false)
const translateItems = ref([])

// 选择材料弹窗
const showUploadDialog = ref(false)
const materialMode = ref('text')
const inputMaterialText = ref('')
const selectedFile = ref(null)
const uploading = ref(false)

// ---------- 英文分词 + 生词标记 ----------
// 已标记的生词（小写原词，用于和原文匹配例句）
const markedWords = ref(new Set())
// 原词 -> 原型（用于"单词"步骤展示与墨墨推送），小写 key
const lemmaMap = ref(new Map())
const lemmatizing = ref(false)

// 已标记生词的例句与译文（由下方 computed 从 translateItems 同步计算）

// ---------- 墨墨推送 ----------
// 两个推送动作各自的加载态（互斥）
const pushingWords = ref(false)
const pushingWordsAndExamples = ref(false)
// 最近一次推送结果（用于面板内展示）
const momoResult = ref(null)

// ---------- 墨墨 Token 配置 ----------
// 配置弹窗与输入内容
const showConfigDialog = ref(false)
const momoToken = ref('')
const savingToken = ref(false)
// 是否已配置墨墨 Token：true 已配置 / false 未配置 / null 未知
const momoTokenSet = ref(null)
// 是否处于"重新设置"编辑态（已配置时默认只读展示）
const tokenEditing = ref(false)
// 是否已配置（仅明确为 true 时才按已配置处理）
const tokenConfigured = computed(() => momoTokenSet.value === true)

// ---------- 个人模型配置 ----------
// 当前生效的 AI 模型配置（后端解析：个人优先，否则全局默认）
const aiConfig = ref(null)
// 编辑态输入
const aiApiKey = ref('')
const aiModel = ref('')
// API Key 处于"重新设置"编辑态（已加载到配置时默认只读展示）
const aiKeyEditing = ref(false)
const savingAiConfig = ref(false)

// 优先使用浏览器内置的 Intl.Segmenter（按 Unicode 词边界切分，更准），不支持时退回正则
const wordSegmenter =
  typeof Intl !== 'undefined' && Intl.Segmenter
    ? new Intl.Segmenter('en', { granularity: 'word' })
    : null

/**
 * 把英文文本切成 { type: 'word' | 'text', value } 序列
 * word 类型渲染成可点击的 span，text 类型（空格、标点等）原样输出
 */
function tokenize(text) {
  if (!text) {
    return []
  }
  const tokens = []
  if (wordSegmenter) {
    for (const { segment, isWordLike } of wordSegmenter.segment(text)) {
      tokens.push({ type: isWordLike ? 'word' : 'text', value: segment })
    }
    return tokens
  }
  // 兜底：Unicode 感知正则，支持带重音的字母
  const re = /[\p{L}\p{M}]+(?:[''][\p{L}\p{M}]+)*/gu
  let last = 0
  let match
  while ((match = re.exec(text)) !== null) {
    if (match.index > last) {
      tokens.push({ type: 'text', value: text.slice(last, match.index) })
    }
    tokens.push({ type: 'word', value: match[0] })
    last = match.index + match[0].length
  }
  if (last < text.length) {
    tokens.push({ type: 'text', value: text.slice(last) })
  }
  return tokens
}

/**
 * 点击单词：切换标记状态（以小写作为去重键）
 */
function toggleWord(word) {
  const key = word.toLowerCase()
  const set = markedWords.value
  if (set.has(key)) {
    set.delete(key)
  } else {
    set.add(key)
  }
  // 标记变化后立即持久化，刷新后仍可恢复
  saveWorkflowState()
}

// 已标记生词（按字母排序，供"单词"步骤展示）
const sortedMarkedWords = computed(() => [...markedWords.value].sort())

// 例句即单词所在的原始译文句子：按单词边界在 translateItems 的 en 中匹配，
// 命中则该条 en 作 sentence、cn 作 translation；未命中进 notFound。
const exampleResult = computed(() => {
  const matched = []
  const notFound = []
  for (const word of sortedMarkedWords.value) {
    const regex = new RegExp(`\\b${word.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\b`, 'i')
    const hit = translateItems.value.find((item) => regex.test(item.en || ''))
    if (hit) {
      matched.push({
        word,
        sentence: (hit.en || '').trim(),
        translation: (hit.cn || '').trim()
      })
    } else {
      notFound.push(word)
    }
  }
  return { matched, notFound }
})
const wordExamples = computed(() => exampleResult.value.matched)
const wordExamplesNotFound = computed(() => exampleResult.value.notFound)

// 用于"单词"步骤展示与墨墨推送：优先用原型，缺失时回退原词
const displayMarkedWords = computed(() =>
  sortedMarkedWords.value.map((w) => lemmaMap.value.get(w) || w)
)

// 反向索引：原型 -> 原词列表（同一原型可能对应多个原词）
const originByLemma = computed(() => {
  const m = new Map()
  for (const origin of sortedMarkedWords.value) {
    const lemma = lemmaMap.value.get(origin) || origin
    if (!m.has(lemma)) {
      m.set(lemma, [])
    }
    m.get(lemma).push(origin)
  }
  return m
})

/**
 * 清空全部已标记生词
 */
function clearMarkedWords() {
  markedWords.value.clear()
  lemmaMap.value.clear()
  momoResult.value = null
  saveWorkflowState()
}

/**
 * 批量还原词性：调用后端接口，把原词 -> 原型写入 lemmaMap
 * 已存在的词不会重复请求；失败时静默回退原词
 */
async function fetchLemmas(words) {
  if (!Array.isArray(words) || words.length === 0) {
    return
  }
  const pending = words.filter((w) => !lemmaMap.value.has(w))
  if (pending.length === 0) {
    return
  }
  lemmatizing.value = true
  try {
    const lemmas = await lemmatizeWords(pending)
    for (let i = 0; i < pending.length; i++) {
      const origin = pending[i]
      const lemma = (Array.isArray(lemmas) && lemmas[i]) || origin
      lemmaMap.value.set(origin, lemma)
    }
  } catch (error) {
    // 还原失败：保留原词，不阻塞用户操作
    ElMessage.warning('词性还原失败，将显示原词: ' + (error.response?.data?.message || error.message))
  } finally {
    lemmatizing.value = false
  }
}

/**
 * 确保当前所有已标记词都尝试过原型还原
 */
async function ensureLemmas() {
  await fetchLemmas(sortedMarkedWords.value)
}

/**
 * 单个原型 chip 的悬浮提示：展示原词信息
 */
function lemmaWordTip(lemma) {
  const origins = originByLemma.value.get(lemma) || []
  const others = origins.filter((o) => o !== lemma)
  if (others.length === 0) {
    return lemma
  }
  return `${lemma}（原词：${others.join('、')}）`
}

/**
 * 在单词步骤按原型 chip 点击：根据该原型对应的所有原词统一切换标记状态
 */
function toggleWordByLemma(lemma) {
  const origins = originByLemma.value.get(lemma) || []
  if (origins.length === 0) {
    return
  }
  const set = markedWords.value
  const someUnmarked = origins.some((o) => !set.has(o))
  for (const origin of origins) {
    if (someUnmarked) {
      set.add(origin)
    } else {
      set.delete(origin)
    }
  }
  // 标记变化后立即持久化
  saveWorkflowState()
}

/**
 * 仅推送单词：把"单词"步骤标记的生词（按原型）追加到墨墨云词本（后端自动去重）
 */
async function pushWordsOnly() {
  if (sortedMarkedWords.value.length === 0) {
    ElMessage.warning('请先在"单词"步骤标记生词')
    return
  }
  // 推送前确保原型已还原（用户可能跳过单词步骤直接到墨墨）
  await ensureLemmas()
  const lemmas = displayMarkedWords.value
  if (lemmas.length === 0) {
    ElMessage.warning('没有可推送的单词')
    return
  }

  pushingWords.value = true
  momoResult.value = null
  try {
    const data = await addMaiMemoWords(lemmas)
    const uniqueWords = Array.isArray(data?.uniqueWords) ? data.uniqueWords : []
    const duplicateWords = Array.isArray(data?.duplicateWords) ? data.duplicateWords : []
    momoResult.value = {
      success: true,
      message: `已推送 ${lemmas.length} 个单词到墨墨`,
      uniqueWords,
      duplicateWords,
      sentenceSummary: null
    }
    ElMessage.success(`已推送 ${lemmas.length} 个单词到墨墨`)
  } catch (error) {
    ElMessage.error('推送单词失败: ' + (error.response?.data?.message || error.message))
  } finally {
    pushingWords.value = false
  }
}

/**
 * 推送单词和例句：单词按原型，例句保持原句原译；未匹配到例句的单词忽略
 */
async function pushWordsAndExamples() {
  if (sortedMarkedWords.value.length === 0) {
    ElMessage.warning('请先在"单词"步骤标记生词')
    return
  }
  // 推送前确保原型已还原
  await ensureLemmas()

  const lemmas = displayMarkedWords.value
  if (lemmas.length === 0) {
    ElMessage.warning('没有可推送的单词')
    return
  }

  // 例句按原词（lowercase）索引：wordExamples[i].word 是小写原词
  const exampleMap = new Map(
    wordExamples.value.map((item) => [String(item.word).toLowerCase(), item])
  )

  // 对每个原型：找到其对应的若干原词，挨个查找第一个能匹配到例句的
  const items = []
  for (const lemma of lemmas) {
    const origins = originByLemma.value.get(lemma) || []
    const matched = origins
      .map((o) => exampleMap.get(o))
      .find((ex) => ex && ex.sentence)
    if (matched) {
      items.push({
        word: lemma,
        sentence: matched.sentence,
        translation: matched.translation || ''
      })
    }
  }

  if (items.length === 0) {
    ElMessage.warning('没有匹配到例句的单词')
    return
  }

  pushingWordsAndExamples.value = true
  momoResult.value = null
  try {
    const data = await pushMaiMemo(items)
    const addWordsResult = data?.addWordsResult || {}
    const uniqueWords = Array.isArray(addWordsResult.uniqueWords) ? addWordsResult.uniqueWords : []
    const duplicateWords = Array.isArray(addWordsResult.duplicateWords)
      ? addWordsResult.duplicateWords
      : []
    momoResult.value = {
      success: true,
      message: `已推送 ${items.length} 个单词及例句到墨墨`,
      uniqueWords,
      duplicateWords,
      sentenceSummary: data?.sentenceSummary || null
    }
    ElMessage.success('推送完成')
  } catch (error) {
    ElMessage.error('推送失败: ' + (error.response?.data?.message || error.message))
  } finally {
    pushingWordsAndExamples.value = false
  }
}

function selectStep(index) {
  // 正在翻译时，"翻译"步骤不可点击
  if (index === 1 && translating.value) {
    return
  }
  currentStep.value = index
  // 点击"翻译"步骤时触发翻译
  if (index === 1) {
    runTranslate()
  }
}

async function runTranslate() {
  if (translating.value) {
    return
  }
  if (!materialText.value && !materialFileData.value) {
    ElMessage.warning('请先选择材料')
    return
  }
  translating.value = true
  translateItems.value = []
  try {
    const items = materialFileData.value
      ? await translateFile(materialFileData.value)
      : await translateText(materialText.value)
    translateItems.value = Array.isArray(items) ? items : []
    ElMessage.success('翻译完成')
  } catch (error) {
    ElMessage.error('翻译失败: ' + (error.response?.data?.message || error.message))
  } finally {
    translating.value = false
  }
}

function openMaterialDialog() {
  selectedFile.value = null
  inputMaterialText.value = materialText.value
  materialMode.value = materialText.value ? 'text' : 'file'
  showUploadDialog.value = true
}

function handleFileChange(file) {
  selectedFile.value = file.raw || file
}

function readFileAsDataURL(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(new Error('文件读取失败'))
    reader.readAsDataURL(file)
  })
}

async function handleUploadConfirm() {
  if (materialMode.value === 'text') {
    if (!inputMaterialText.value.trim()) {
      ElMessage.warning('请输入中文文本')
      return
    }
    materialText.value = inputMaterialText.value.trim()
    materialFileData.value = ''
    documentName.value = '粘贴的中文文本'
  } else {
    if (!selectedFile.value) {
      ElMessage.warning('请先选择文件')
      return
    }
    uploading.value = true
    try {
      const dataUrl = await readFileAsDataURL(selectedFile.value)
      materialFileData.value = dataUrl
      materialText.value = ''
      documentName.value = selectedFile.value.name
    } catch (error) {
      ElMessage.error('文件读取失败: ' + (error.message || error))
      return
    } finally {
      uploading.value = false
    }
  }

  // 更换材料后清空上一次的翻译与生词结果
  translateItems.value = []
  lemmaMap.value.clear()

  showUploadDialog.value = false
  ElMessage.success('材料已就绪')
}

function handleUploadCancel() {
  showUploadDialog.value = false
}

function handleDialogClosed() {
  selectedFile.value = null
}

async function handleConfig() {
  // 打开配置弹窗：清空输入框、重置为只读态，并查询当前配置以决定展示形态
  momoToken.value = ''
  tokenEditing.value = false
  aiApiKey.value = ''
  aiKeyEditing.value = false
  showConfigDialog.value = true
  await Promise.all([fetchTokenStatus(), fetchAiConfig()])
}

/**
 * 查询当前生效的 AI 模型配置（个人优先，apiKey 脱敏回显）
 */
async function fetchAiConfig() {
  try {
    const data = await getAiConfig()
    aiConfig.value = data || null
    aiModel.value = data?.model || ''
  } catch (error) {
    // 查询失败时按未加载处理，展示为可输入态
    aiConfig.value = null
  }
}

/**
 * 切换到 API Key 编辑态，重新输入
 */
function handleResetAiKey() {
  aiKeyEditing.value = true
  aiApiKey.value = ''
}

/**
 * 删除个人配置，回落到全局默认
 */
async function handleDeleteAiConfig() {
  savingAiConfig.value = true
  try {
    const data = await deleteAiConfig()
    ElMessage.success(data?.message || '已恢复全局默认配置')
    aiKeyEditing.value = false
    aiApiKey.value = ''
    await fetchAiConfig()
  } catch (error) {
    ElMessage.error('恢复默认失败: ' + (error.response?.data?.message || error.message))
  } finally {
    savingAiConfig.value = false
  }
}

function handleResetToken() {
  // 已配置状态下切换到编辑态，重新输入
  tokenEditing.value = true
  momoToken.value = ''
}

function handleConfigCancel() {
  if (tokenConfigured.value && tokenEditing.value) {
    // 已配置时，取消编辑退回只读状态，不关闭弹窗
    tokenEditing.value = false
    momoToken.value = ''
    return
  }
  if (aiConfig.value && aiKeyEditing.value) {
    // API Key 取消编辑，退回只读状态
    aiKeyEditing.value = false
    aiApiKey.value = ''
    return
  }
  showConfigDialog.value = false
}

async function handleConfigConfirm() {
  // ----- 墨墨 Token -----
  const token = momoToken.value.trim()
  const tokenActive = !tokenConfigured.value || tokenEditing.value
  const tokenChanged = tokenActive && token !== ''

  // ----- 模型配置 -----
  const apiKey = aiApiKey.value.trim()
  const model = aiModel.value.trim()
  const modelChanged = aiConfig.value ? model !== (aiConfig.value.model || '') : model !== ''
  const aiChanged = apiKey !== '' || modelChanged

  if (!tokenChanged && !aiChanged) {
    if (tokenActive && !tokenConfigured.value) {
      ElMessage.warning('请输入墨墨 API Token')
      return
    }
    ElMessage.info('配置未修改')
    showConfigDialog.value = false
    return
  }

  // 保存墨墨 Token（后端会先探活校验，无效则返回错误、不会保存）
  if (tokenChanged) {
    savingToken.value = true
    try {
      const data = await setMaiMemoToken(token)
      ElMessage.success(data?.message || 'Token 设置成功')
      momoTokenSet.value = true
      tokenEditing.value = false
      momoToken.value = ''
    } catch (error) {
      ElMessage.error('Token 设置失败: ' + (error.response?.data?.message || error.message))
      return
    } finally {
      savingToken.value = false
    }
  }

  // 保存模型配置：apiKey 未输入新值时传空字符串（后端视为保持不变），model 始终传当前值
  if (aiChanged) {
    savingAiConfig.value = true
    try {
      const payload = {
        apiKey: apiKey || '',
        model: model
      }
      const data = await saveAiConfig(payload)
      ElMessage.success(data?.message || '模型配置已保存')
      aiKeyEditing.value = false
      aiApiKey.value = ''
      await fetchAiConfig()
    } catch (error) {
      ElMessage.error('模型配置保存失败: ' + (error.response?.data?.message || error.message))
      return
    } finally {
      savingAiConfig.value = false
    }
  }

  showConfigDialog.value = false
}

/**
 * 查询墨墨 Token 是否已配置（进入"墨墨"步骤时调用）
 */
async function fetchTokenStatus() {
  try {
    const data = await getMaiMemoTokenStatus()
    momoTokenSet.value = !!data?.hasToken
  } catch (error) {
    // 查询失败时保持未知状态，避免误提示
    momoTokenSet.value = null
  }
}

async function handleUser() {
  try {
    const response = await axios.get('/api/user/info')
    const userId = response.data?.userId
    if (userId) {
      ElMessage.info(`当前用户 ID：${userId}`)
    } else {
      ElMessage.warning('未获取到用户信息，请先登录')
    }
  } catch (error) {
    ElMessage.error('获取用户信息失败: ' + (error.response?.data?.message || error.message))
  }
}

// 工作流状态缓存 key
const CACHE_KEY = 'translate_workflow_state'

/**
 * 保存工作流状态到会话缓存（同一标签页内刷新可恢复，关闭标签页后清空）
 * 图片 / PDF 的 data URI 较大，不持久化，刷新后需重新选择文件
 */
function saveWorkflowState() {
  try {
    sessionStorage.setItem(CACHE_KEY, JSON.stringify({
      documentName: documentName.value,
      materialText: materialText.value,
      translateItems: translateItems.value,
      currentStep: currentStep.value,
      timestamp: Date.now()
    }))
  } catch (error) {
    console.error('保存工作流缓存失败:', error)
  }
}

/**
 * 从会话缓存恢复工作流状态
 */
function loadWorkflowState() {
  try {
    const cached = sessionStorage.getItem(CACHE_KEY)
    if (!cached) {
      return
    }
    const state = JSON.parse(cached)
    documentName.value = state.documentName || ''
    materialText.value = state.materialText || ''
    translateItems.value = state.translateItems || []
    currentStep.value = state.currentStep || 0
    // 标记的生词不持久化，刷新后清空
  } catch (error) {
    console.error('恢复工作流缓存失败:', error)
  }
}

// 状态变化时自动持久化
watch(
  [documentName, materialText, translateItems, currentStep],
  saveWorkflowState,
  { deep: true }
)

// 进入"单词"/"墨墨"步骤或标记变化时，补做原型还原与 Token 状态检查
watch(
  () => [currentStep.value, sortedMarkedWords.value.join('|')],
  () => {
    // 进入"单词"步骤时，确保已标记词已尝试还原为原型
    if (currentStep.value === 3) {
      ensureLemmas()
    }
    // 进入"墨墨"步骤时查询 Token 配置状态，未配置则给出提示；并补一次原型还原
    if (currentStep.value === 4) {
      fetchTokenStatus()
      ensureLemmas()
    }
  }
)

onMounted(() => {
  loadWorkflowState()
  // 刷新后若停留在"单词"/"墨墨"步骤，补一次原型还原（缓存可能为空）
  if (currentStep.value === 3 || currentStep.value === 4) {
    ensureLemmas()
  }
  // 刷新后若停留在"墨墨"步骤，同步 Token 配置状态
  if (currentStep.value === 4) {
    fetchTokenStatus()
  }
})
</script>

<style scoped>
* {
  margin: 0;
  padding: 0;
  box-sizing: border-box;
}

.workflow-layout {
  height: 100vh;
  display: flex;
  flex-direction: column;
  background: #ffffff;
  color: #343541;
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
}

/* 顶部导航 */
.top-nav {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 24px;
  border-bottom: 1px solid #e5e5e5;
  background: #ffffff;
  flex-shrink: 0;
}

.nav-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.back-link {
  font-size: 14px;
  color: #6b6b6f;
  text-decoration: none;
  transition: color 0.2s;
  white-space: nowrap;
}

.back-link:hover {
  color: #10a37f;
}

.app-title {
  font-size: 18px;
  font-weight: 500;
  color: #343541;
}

.nav-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.nav-btn {
  height: 36px;
  padding: 0 18px;
  font-size: 14px;
  font-weight: 500;
  border-radius: 8px;
  background: transparent;
  border: 1px solid #e5e5e5;
  color: #343541;
}

.nav-btn:hover {
  background: #ececf1;
  border-color: #c7c7cc;
}

/* 主体 */
.workflow-body {
  flex: 1;
  min-height: 0;
}

/* 侧边栏 */
.sidebar {
  height: 100%;
  width: 100%;
  background: #f7f7f8;
  display: flex;
  flex-direction: column;
  border-right: 1px solid #e5e5e5;
}

.sidebar-actions {
  padding: 16px;
  border-bottom: 1px solid #e5e5e5;
}

.new-task-btn {
  width: 100%;
  height: 40px;
  justify-content: center;
  background: transparent;
  border: 1px solid #e5e5e5;
  color: #343541;
  border-radius: 8px;
  font-size: 14px;
  font-weight: 500;
}

.new-task-btn:hover {
  background: #ececf1;
  border-color: #c7c7cc;
}

.btn-icon {
  font-size: 16px;
  margin-right: 6px;
}

.section-title {
  font-size: 12px;
  color: #6b6b6f;
  margin-bottom: 8px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
  flex-shrink: 0;
}

/* 当前材料 */
.document-section {
  padding: 16px;
  border-bottom: 1px solid #e5e5e5;
  flex-shrink: 0;
}

.document-name {
  font-size: 14px;
  font-weight: 500;
  color: #343541;
  padding: 8px 12px;
  border-radius: 8px;
  background: #ffffff;
  border: 1px solid #e5e5e5;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.document-preview {
  margin-top: 8px;
  font-size: 12px;
  color: #8e8e93;
  line-height: 1.6;
  word-break: break-word;
}

.material-image {
  display: block;
  max-width: 100%;
  height: auto;
  border-radius: 8px;
  border: 1px solid #e5e5e5;
}

.material-mode-group {
  align-self: flex-start;
}

.material-dialog-textarea :deep(.el-textarea__inner) {
  border-radius: 8px;
  font-size: 14px;
  line-height: 1.6;
  resize: vertical;
}

/* 主内容区 */
.main-content {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: #ffffff;
  overflow: hidden;
}

/* 步骤条 */
.step-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 20px 24px;
  border-bottom: 1px solid #e5e5e5;
  flex-shrink: 0;
}

.step-item {
  padding: 8px 18px;
  font-size: 14px;
  font-weight: 500;
  color: #343541;
  border: 1px solid #e5e5e5;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
  user-select: none;
}

.step-item:not(.is-disabled):hover {
  background: #ececf1;
  border-color: #c7c7cc;
}

.step-item.is-disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.step-item.is-done {
  color: #10a37f;
  border-color: rgba(16, 163, 127, 0.4);
  background: rgba(16, 163, 127, 0.06);
}

.step-item.is-active {
  color: #ffffff;
  background: #10a37f;
  border-color: #10a37f;
}

.step-arrow {
  font-size: 14px;
  color: #c7c7cc;
}

.step-arrow.is-done {
  color: #10a37f;
}

/* 步骤内容区 */
.step-content {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 32px 24px;
  background: #f7f7f8;
}

.step-panel {
  height: 100%;
}

.panel-placeholder {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  color: #6b6b6f;
}

/* 材料内容 / 翻译与意群结果 */
.result-card {
  max-width: 880px;
  margin: 0 auto;
  background: #ffffff;
  border: 1px solid #e5e5e5;
  border-radius: 12px;
  padding: 28px 32px;
}

.result-item {
  padding-bottom: 20px;
  margin-bottom: 20px;
  border-bottom: 1px solid #f0f0f0;
}

.result-item:last-child {
  padding-bottom: 0;
  margin-bottom: 0;
  border-bottom: none;
}

.result-en {
  font-size: 16px;
  line-height: 1.8;
  color: #2c3e50;
  margin-bottom: 8px;
  word-break: break-word;
}

.result-cn {
  font-size: 15px;
  line-height: 1.8;
  color: #6b6b6f;
  word-break: break-word;
}

.chunk-separator {
  color: #d03050;
  font-weight: 700;
}

/* 英文单词：可点击标记 */
.word {
  cursor: pointer;
  border-radius: 4px;
  transition: background 0.15s, color 0.15s;
}

.word:hover {
  background: rgba(16, 163, 127, 0.12);
}

.word.is-marked {
  color: #0d8c6d;
  font-weight: 600;
  background: rgba(16, 163, 127, 0.16);
  box-shadow: inset 0 -2px 0 #10a37f;
}

/* 单词步骤：已标记生词列表 */
.word-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.word-count {
  font-size: 14px;
  color: #6b6b6f;
}

.lemmatizing-hint {
  margin-left: 8px;
  font-size: 12px;
  color: #8e8e93;
}

.clear-word-btn {
  height: 32px;
  padding: 0 14px;
  font-size: 13px;
  border-radius: 8px;
  background: transparent;
  border: 1px solid #e5e5e5;
  color: #343541;
}

.clear-word-btn:hover {
  background: #ececf1;
  border-color: #c7c7cc;
}

.word-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.marked-word {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  font-size: 14px;
  color: #0d8c6d;
  background: rgba(16, 163, 127, 0.1);
  border: 1px solid rgba(16, 163, 127, 0.35);
  border-radius: 8px;
  cursor: pointer;
  transition: background 0.15s, border-color 0.15s;
}

.marked-word:hover {
  background: rgba(16, 163, 127, 0.18);
  border-color: #10a37f;
}

.remove-icon {
  font-weight: 700;
  color: #8e8e93;
}

.marked-word:hover .remove-icon {
  color: #d03050;
}

/* 单词步骤：例句与译文 */
.word-examples {
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid #f0f0f0;
}

.examples-section-title {
  font-size: 12px;
  color: #6b6b6f;
  text-transform: uppercase;
  letter-spacing: 0.5px;
  margin-bottom: 16px;
}

.example-item {
  padding-bottom: 16px;
  margin-bottom: 16px;
  border-bottom: 1px solid #f0f0f0;
}

.example-item:last-child {
  padding-bottom: 0;
  margin-bottom: 0;
  border-bottom: none;
}

.example-word {
  font-size: 16px;
  font-weight: 600;
  color: #10a37f;
  margin-bottom: 6px;
}

.example-sentence {
  font-size: 15px;
  line-height: 1.8;
  color: #2c3e50;
  word-break: break-word;
}

.example-sentence .hit {
  color: #0d8c6d;
  font-weight: 600;
  border-radius: 4px;
  background: rgba(16, 163, 127, 0.16);
  box-shadow: inset 0 -2px 0 #10a37f;
}

.example-translation {
  font-size: 14px;
  line-height: 1.8;
  color: #6b6b6f;
  margin-top: 6px;
  word-break: break-word;
}

.examples-empty {
  font-size: 13px;
  color: #8e8e93;
}

.examples-notfound {
  margin-top: 12px;
  font-size: 13px;
  color: #8e8e93;
}

/* 墨墨步骤：单词列表使用只读样式 */
.marked-word.is-static {
  cursor: default;
}

.marked-word.is-static:hover {
  background: rgba(16, 163, 127, 0.1);
  border-color: rgba(16, 163, 127, 0.35);
}

/* 墨墨步骤：推送操作 */
.momo-hint {
  font-size: 12px;
  color: #10a37f;
  background: rgba(16, 163, 127, 0.1);
  border-radius: 999px;
  padding: 3px 10px;
}

.momo-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid #f0f0f0;
}

.momo-btn {
  min-width: 140px;
}

.momo-btn.el-button {
  border-radius: 8px;
  font-size: 14px;
}

.momo-result {
  margin-top: 20px;
  padding: 16px 18px;
  border-radius: 10px;
  font-size: 13px;
  line-height: 1.8;
}

.momo-result.is-success {
  background: rgba(16, 163, 127, 0.08);
  border: 1px solid rgba(16, 163, 127, 0.3);
  color: #0d8c6d;
}

.momo-result.is-error {
  background: rgba(208, 48, 80, 0.08);
  border: 1px solid rgba(208, 48, 80, 0.3);
  color: #d03050;
}

.momo-result-title {
  font-weight: 600;
  margin-bottom: 6px;
}

.momo-result-line {
  color: #6b6b6f;
  word-break: break-word;
}

/* 材料内容 */
.material-loading,
.material-content {
  max-width: 880px;
  margin: 0 auto;
  background: #ffffff;
  border: 1px solid #e5e5e5;
  border-radius: 12px;
  padding: 28px 32px;
}

.material-loading {
  min-height: 200px;
}

.material-content-title {
  font-size: 20px;
  font-weight: 600;
  color: #343541;
  padding-bottom: 16px;
  margin-bottom: 16px;
  border-bottom: 1px solid #e5e5e5;
}

.material-content-body {
  font-size: 15px;
  line-height: 1.9;
  color: #343541;
  white-space: pre-wrap;
  word-break: break-word;
}

.placeholder-icon {
  font-size: 64px;
  margin-bottom: 24px;
  opacity: 0.5;
}

.panel-placeholder h2 {
  font-size: 24px;
  font-weight: 500;
  color: #343541;
  margin-bottom: 12px;
}

.panel-placeholder p {
  font-size: 14px;
}

/* 上传弹窗 */
.upload-dialog-body {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  padding: 8px 0 4px;
}

.upload-hint {
  font-size: 13px;
  color: #6b6b6f;
}

.upload-area {
  display: flex;
  justify-content: center;
}

.upload-select-btn {
  height: 40px;
  padding: 0 24px;
  font-size: 14px;
  font-weight: 500;
  border-radius: 8px;
  background: transparent;
  border: 1px solid #e5e5e5;
  color: #343541;
}

.upload-select-btn:hover {
  background: #ececf1;
  border-color: #c7c7cc;
}

.selected-file {
  display: flex;
  align-items: center;
  gap: 8px;
  max-width: 100%;
  padding: 8px 12px;
  border-radius: 8px;
  background: rgba(16, 163, 127, 0.08);
  border: 1px solid rgba(16, 163, 127, 0.3);
}

.selected-file-icon {
  font-size: 16px;
}

.selected-file-name {
  font-size: 13px;
  color: #10a37f;
  max-width: 280px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.selected-file-empty {
  font-size: 13px;
  color: #8e8e93;
}

.dialog-btn {
  height: 36px;
  padding: 0 20px;
  font-size: 14px;
  border-radius: 8px;
  background: transparent;
  border: 1px solid #e5e5e5;
  color: #343541;
}

.dialog-btn:hover {
  background: #ececf1;
  border-color: #c7c7cc;
}

.dialog-btn-primary {
  color: #ffffff;
  background: #10a37f;
  border-color: #10a37f;
}

.dialog-btn-primary:hover {
  color: #ffffff;
  background: #0d8c6d;
  border-color: #0d8c6d;
}

/* 配置弹窗 */
.config-dialog-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 8px 0 4px;
}

.config-section-title {
  font-size: 14px;
  font-weight: 600;
  color: #343541;
}

.config-divider {
  height: 1px;
  margin: 4px 0;
  background: #e5e5e5;
}

.config-reset-default {
  display: flex;
  justify-content: flex-end;
}

.config-field-label {
  font-size: 13px;
  font-weight: 500;
  color: #343541;
}

/* 已配置只读态：状态值 + 重新设置 */
.config-status-row {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 32px;
  padding: 0 11px;
  border: 1px solid #e5e5e5;
  border-radius: 6px;
  background: #f7f7f8;
}

.config-status-value {
  font-size: 14px;
  color: #8e8e93;
  letter-spacing: 1px;
  flex: 1;
}

.config-reset-btn {
  padding: 0;
  font-size: 13px;
}

.config-reset-btn.el-button.is-link {
  color: #10a37f;
}

.config-hint {
  font-size: 12px;
  line-height: 1.7;
  color: #8e8e93;
}

/* 墨墨步骤：未配置 Token 提示 */
.momo-token-warning {
  max-width: 880px;
  margin: 0 auto 16px;
  padding: 10px 16px;
  font-size: 13px;
  line-height: 1.7;
  color: #d08a00;
  background: rgba(240, 173, 0, 0.1);
  border: 1px solid rgba(240, 173, 0, 0.35);
  border-radius: 10px;
}

/* 覆盖 Element Plus 主色 */
:deep(.el-button--primary) {
  --el-button-bg-color: #10a37f;
  --el-button-border-color: #10a37f;
  --el-button-hover-bg-color: #0d8c6d;
  --el-button-hover-border-color: #0d8c6d;
}
</style>
