/**
 * API 封装工具类
 * 提供后端接口的统一调用方法
 */
import axios from 'axios'

/**
 * 翻译图片或 PDF 文件（data URI），返回逐段翻译结果（含意群 chunks）
 * @param {string} fileData 图片或 PDF 的 data URI，如 data:image/png;base64,...
 * @returns {Promise<Array<{index: number, en: string, cn: string, chunks: string[]}>>}
 */
export async function translateFile(fileData) {
  const res = await axios.post('/api/translate', { fileData })
  return res.data
}

/**
 * 翻译中文文本，返回逐段翻译结果（含意群 chunks）
 * @param {string} content 待翻译的中文文本
 * @returns {Promise<Array<{index: number, en: string, cn: string, chunks: string[]}>>}
 */
export async function translateText(content) {
  const res = await axios.post('/api/translate/text', { content })
  return res.data
}

/**
 * 词性还原：将单词列表还原为原型，输出顺序与输入一致
 * @param {string[]} words 待还原的单词列表
 * @returns {Promise<string[]>} 原型列表（与输入顺序一一对应）
 */
export async function lemmatizeWords(words) {
  const res = await axios.post('/api/word/lemmatize', { words })
  return Array.isArray(res.data?.lemmas) ? res.data.lemmas : []
}

/**
 * 查询当前用户生效的 AI 模型配置（个人优先，否则全局默认；apiKey 脱敏回显）
 * @returns {Promise<{apiKey: string, model: string, source: string, personal: boolean}>}
 */
export async function getAiConfig() {
  const res = await axios.get('/api/ai-config')
  return res.data
}

/**
 * 保存当前用户的个人 AI 模型配置（空字段表示保持不变）
 * @param {{apiKey?: string, model?: string}} config 待保存的配置
 * @returns {Promise<{success: boolean, message: string}>}
 */
export async function saveAiConfig(config = {}) {
  const res = await axios.put('/api/ai-config', config)
  return res.data
}

/**
 * 删除当前用户的个人 AI 模型配置，回落到全局默认
 * @returns {Promise<{success: boolean, message: string}>}
 */
export async function deleteAiConfig() {
  const res = await axios.delete('/api/ai-config')
  return res.data
}

/**
 * 设置墨墨 API Token（后端会先探活校验，无效则不保存）
 * @param {string} token 墨墨 API Token
 * @returns {Promise<{success: boolean, message: string, notepadId?: string}>}
 */
export async function setMaiMemoToken(token) {
  const res = await axios.post('/api/maiMemo/set-token', { token })
  return res.data
}

/**
 * 查询当前用户是否已配置墨墨 Token
 * @returns {Promise<{success: boolean, hasToken: boolean}>}
 */
export async function getMaiMemoTokenStatus() {
  const res = await axios.get('/api/maiMemo/token-status')
  return res.data
}

/**
 * 仅推送单词：向已有云词本追加单词（后端自动去重）
 * @param {string[]} words 要追加的单词列表
 * @returns {Promise<{success: boolean, uniqueWords: string[], duplicateWords: string[]}>}
 */
export async function addMaiMemoWords(words) {
  const res = await axios.post('/api/maiMemo/add-words', { words })
  return res.data
}

/**
 * 推送单词和例句：将单词列表加到生词本，然后逐个添加例句
 * @param {Array<{word: string, sentence: string, translation: string}>} items 单词列表，每个元素包含 word/sentence/translation
 * @returns {Promise<{success: boolean, addWordsResult: object, sentenceSummary: object, sentenceResults: object[]}>}
 */
export async function pushMaiMemo(items) {
  const res = await axios.post('/api/maiMemo/push', { items })
  return res.data
}
