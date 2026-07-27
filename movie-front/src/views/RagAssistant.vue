<template>
  <el-container class="rag-page">
    <el-aside width="220px" class="sidebar">
      <div class="brand-logo" @click="$router.push('/home')">
        <span class="logo-icon">▶</span>
        <span class="logo-text">MOVIE ONLINE</span>
      </div>

      <el-menu default-active="3" class="side-menu" :router="false">
        <el-menu-item index="1" @click="$router.push('/home')">
          <el-icon><HomeFilled /></el-icon>
          <span>首页推荐</span>
        </el-menu-item>
        <el-menu-item index="2" @click="$router.push('/library')">
          <el-icon><VideoCamera /></el-icon>
          <span>高分电影</span>
        </el-menu-item>
        <el-menu-item index="3">
          <el-icon><ChatDotRound /></el-icon>
          <span>RAG 助手</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container class="main-shell">
      <el-header class="top-header">
        <div>
          <p class="page-tip">Movie Q&A</p>
          <h1 class="page-title">电影问答助手</h1>
          <p class="page-subtitle">结合电影库内容回答问题，并尽量给出可点击的参考电影。</p>
        </div>
        <el-button plain @click="resetConversation">清空对话</el-button>
      </el-header>

      <el-main class="content-area">
        <section class="assistant-stage">
          <div class="top-panels">
            <div v-if="activeMovie" class="focus-card focus-card--inline">
              <div class="focus-copy">
                <span class="focus-tag">当前电影上下文</span>
                <h2>{{ activeMovie.name }}</h2>
                <p>{{ activeMovie.descri || '已自动带入当前电影上下文，你可以继续追问剧情、主题、演员或相似电影。' }}</p>
              </div>
              <div class="focus-actions">
                <el-button type="danger" plain @click="askPresetQuestion(`分析一下《${activeMovie.name}》为什么值得推荐`)">
                  分析这部电影
                </el-button>
                <el-button @click="router.push(`/movie/${activeMovie.mid}`)">查看详情</el-button>
              </div>
            </div>

            <div v-if="recentMovies.length" class="recent-panel">
              <div class="panel-head">
                <span>近期看过</span>
              </div>
              <div class="recent-grid">
                <button
                  v-for="movie in recentMovies.slice(0, 4)"
                  :key="movie.mid"
                  type="button"
                  class="recent-card"
                  @click="openMovieContext(movie)"
                >
                  <img :src="movie.image || defaultPoster" :alt="movie.name" class="recent-poster" />
                  <span>{{ movie.name }}</span>
                </button>
              </div>
            </div>

            <div class="prompt-panel">
              <div class="panel-head">
                <span>{{ activeMovie ? '围绕当前电影继续提问' : '快捷提问' }}</span>
              </div>
              <div class="quick-list">
                <el-button
                  v-for="prompt in quickPrompts"
                  :key="prompt"
                  text
                  class="quick-chip"
                  @click="askPresetQuestion(prompt)"
                >
                  {{ prompt }}
                </el-button>
              </div>
            </div>
          </div>

          <section class="chat-card">
            <div ref="messageListRef" class="message-list">
              <div
                v-for="message in messages"
                :key="message.id"
                :class="['message-row', `role-${message.role}`]"
              >
                <div class="message-avatar">{{ message.role === 'user' ? '我' : 'AI' }}</div>
                <div class="message-bubble">
                  <div class="message-meta">
                    <strong>{{ message.role === 'user' ? '你' : '电影助手' }}</strong>
                    <span>{{ message.time }}</span>
                  </div>
                  <p class="message-text">{{ message.content }}</p>

                  <div v-if="message.sources?.length" class="source-list">
                    <div
                      v-for="(source, index) in message.sources"
                      :key="`${message.id}-${index}`"
                      class="source-item"
                    >
                      <div class="source-head">
                        <strong>{{ source.title || source.name || `来源 ${index + 1}` }}</strong>
                        <span v-if="source.score !== null && source.score !== undefined">
                          {{ formatScore(source.score) }}
                        </span>
                      </div>
                      <p v-if="source.content">{{ source.content }}</p>
                      <div class="source-actions">
                        <span v-if="source.meta">{{ source.meta }}</span>
                        <el-button
                          v-if="source.mid"
                          link
                          type="danger"
                          @click="router.push(`/movie/${source.mid}`)"
                        >
                          查看电影
                        </el-button>
                      </div>
                    </div>
                  </div>
                </div>
              </div>

              <div v-if="loading" class="message-row role-assistant">
                <div class="message-avatar">AI</div>
                <div class="message-bubble loading-bubble">正在整理电影库内容...</div>
              </div>
            </div>

            <div class="composer">
              <el-input
                v-model="draft"
                type="textarea"
                :rows="4"
                resize="none"
                placeholder="问电影剧情、推荐理由、相似影片、演员导演都可以"
                @keydown.enter.exact.prevent="sendMessage"
              />

              <div class="composer-footer">
                <span class="composer-note">
                  当前优先调用 `/rag/chat`，并为大模型问答单独放宽了超时时间。
                </span>
                <div class="composer-actions">
                  <el-button @click="draft = ''">清空输入</el-button>
                  <el-button type="danger" :loading="loading" @click="sendMessage">发送</el-button>
                </div>
              </div>
            </div>
          </section>
        </section>
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ChatDotRound, HomeFilled, VideoCamera } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import request from '../utils/request'

const route = useRoute()
const router = useRouter()

const currentUsername = localStorage.getItem('currentUsername') || ''
const genreStorageKey = `userGenres_${currentUsername}`
const defaultPoster = 'https://via.placeholder.com/300x450/222222/999999?text=No+Poster'

const draft = ref('')
const loading = ref(false)
const messageListRef = ref(null)
const recentMovies = ref([])
const activeMovie = ref(null)
const autoAskedKey = ref('')
const sessionId = ref(`rag-${Date.now().toString(36)}`)

const messages = ref([
  createAssistantMessage('你好，我可以结合片库内容回答电影问题，也可以基于你最近看过的电影继续聊。')
])

const preferredGenres = computed(() => {
  try {
    return JSON.parse(localStorage.getItem(genreStorageKey)) || []
  } catch {
    return []
  }
})

const quickPrompts = computed(() => {
  if (activeMovie.value?.name) {
    return [
      `《${activeMovie.value.name}》适合什么样的观众？`,
      `不剧透地介绍一下《${activeMovie.value.name}》`,
      `《${activeMovie.value.name}》和哪些电影气质接近？`
    ]
  }

  const leadGenre = preferredGenres.value[0]
  if (leadGenre) {
    return [
      `推荐几部高分 ${leadGenre} 电影`,
      '最近值得补看的经典电影有哪些？',
      '帮我挑一部今晚适合看的电影'
    ]
  }

  return [
    '推荐三部高分科幻电影',
    '最近值得补看的经典电影有哪些？',
    '帮我挑一部今晚适合看的电影'
  ]
})

watch(
  messages,
  async () => {
    await nextTick()
    if (messageListRef.value) {
      messageListRef.value.scrollTop = messageListRef.value.scrollHeight
    }
  },
  { deep: true }
)

watch(
  () => route.query,
  () => {
    hydrateRouteContext()
  },
  { deep: true }
)

onMounted(() => {
  loadRecentHistory()
  hydrateRouteContext()
})

function createAssistantMessage(content, sources = []) {
  return {
    id: `assistant-${Date.now()}-${Math.random().toString(16).slice(2, 8)}`,
    role: 'assistant',
    content,
    sources,
    time: formatTime()
  }
}

function createUserMessage(content) {
  return {
    id: `user-${Date.now()}-${Math.random().toString(16).slice(2, 8)}`,
    role: 'user',
    content,
    time: formatTime()
  }
}

function formatTime() {
  return new Date().toLocaleTimeString('zh-CN', {
    hour: '2-digit',
    minute: '2-digit'
  })
}

function formatScore(score) {
  const numericScore = Number(score)
  return Number.isNaN(numericScore) ? String(score) : `score ${numericScore.toFixed(3)}`
}

function resetConversation() {
  sessionId.value = `rag-${Date.now().toString(36)}`
  draft.value = ''
  messages.value = [
    createAssistantMessage('新对话已经开始。你可以继续问电影推荐、剧情解读或相似影片。')
  ]
}

function askPresetQuestion(question) {
  draft.value = question
}

function openMovieContext(movie) {
  router.push({
    path: '/rag',
    query: {
      movieId: movie.mid,
      question: `帮我分析一下《${movie.name}》值不值得看`
    }
  })
}

async function loadRecentHistory() {
  try {
    const res = await request.get('/user/history/list')
    recentMovies.value = Array.isArray(res.data) ? res.data : []
  } catch {
    recentMovies.value = []
  }
}

async function hydrateRouteContext() {
  const movieId = route.query.movieId
  const question = typeof route.query.question === 'string' ? route.query.question : ''
  const autoAsk = route.query.autoAsk === '1'

  if (movieId) {
    await loadMovieContext(movieId)
  } else {
    activeMovie.value = null
  }

  if (question) {
    draft.value = question
  }

  const routeKey = `${movieId || ''}-${question}-${autoAsk}`
  if (question && autoAsk && autoAskedKey.value !== routeKey) {
    autoAskedKey.value = routeKey
    await sendMessage()
  }
}

async function loadMovieContext(movieId) {
  if (activeMovie.value?.mid && String(activeMovie.value.mid) === String(movieId)) {
    return
  }

  try {
    const res = await request.get(`/movie/info/${movieId}`)
    activeMovie.value = res.data || null
  } catch {
    activeMovie.value = null
  }
}

function normalizeSources(rawSources) {
  if (!Array.isArray(rawSources)) {
    return []
  }

  return rawSources.map((item) => ({
    title: item.title || item.docTitle || item.fileName || item.source || item.movieName,
    name: item.name,
    content: item.content || item.text || item.chunk || item.snippet || '',
    score: item.score ?? item.similarity ?? item.distance ?? item.rerankScore ?? item.recallScore ?? null,
    mid: item.mid || item.movieId || item.id || null,
    meta: [item.chunkType || '', item.reason || '', item.page ? `page ${item.page}` : '', item.section || item.indexName || '']
      .filter(Boolean)
      .join(' | ')
  }))
}

function normalizeResponse(payload) {
  const root = payload?.data ?? payload?.map ?? payload ?? {}
  const rawString = typeof root === 'string' ? root : ''
  const answer =
    rawString ||
    root.answer ||
    root.content ||
    root.reply ||
    root.result ||
    root.output ||
    root.message ||
    root.data?.answer ||
    ''

  return {
    answer:
      typeof answer === 'string' && answer.trim()
        ? answer.trim()
        : '接口已返回结果，但没有识别到标准答案字段，请检查后端 RAG 返回结构。',
    sources: normalizeSources(
      root.sources ||
      root.references ||
      root.docs ||
      root.documents ||
      root.chunks ||
      root.data?.sources ||
      root.data?.references
    )
  }
}

function extractErrorMessage(error, fallbackMessage = 'RAG 请求失败，请稍后重试') {
  if (typeof error === 'string' && error.trim()) {
    return error.trim()
  }

  const message =
    error?.response?.data?.msg ||
    error?.response?.data?.message ||
    error?.response?.data?.data ||
    error?.message ||
    ''

  return typeof message === 'string' && message.trim() ? message.trim() : fallbackMessage
}

async function requestRagAnswer(payload) {
  try {
    return await request.post(
      '/rag/chat',
      payload,
      {
        timeout: 30000,
        suppressBusinessErrorMessage: true,
        suppressNetworkErrorMessage: true
      }
    )
  } catch (chatError) {
    try {
      return await request.post(
        '/rag/retrieve',
        {
          question: payload.question,
          topK: 5
        },
        {
          timeout: 30000,
          suppressBusinessErrorMessage: true,
          suppressNetworkErrorMessage: true
        }
      )
    } catch (retrieveError) {
      throw new Error(extractErrorMessage(retrieveError, extractErrorMessage(chatError)))
    }
  }
}

async function sendMessage() {
  const question = draft.value.trim()
  if (!question || loading.value) {
    return
  }

  messages.value.push(createUserMessage(question))
  draft.value = ''
  loading.value = true

  const payload = {
    question,
    query: question,
    message: question,
    sessionId: sessionId.value,
    history: messages.value.slice(-8).map((item) => ({
      role: item.role,
      content: item.content
    })),
    userContext: {
      username: currentUsername,
      preferredGenres: preferredGenres.value,
      recentMovies: recentMovies.value.slice(0, 5).map((movie) => ({
        mid: movie.mid,
        name: movie.name
      }))
    },
    movieContext: activeMovie.value
      ? {
          mid: activeMovie.value.mid,
          name: activeMovie.value.name,
          genres: activeMovie.value.genres,
          directors: activeMovie.value.directors,
          actors: activeMovie.value.actors,
          descri: activeMovie.value.descri
        }
      : null
  }

  try {
    const response = await requestRagAnswer(payload)
    const normalized = normalizeResponse(response)
    messages.value.push(createAssistantMessage(normalized.answer, normalized.sources))
  } catch (error) {
    const errorMessage = extractErrorMessage(error)
    messages.value.push(createAssistantMessage(errorMessage))
    ElMessage.error(errorMessage)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.rag-page {
  height: 100vh;
  background-color: #141414;
  overflow: hidden;
}

.sidebar {
  background-color: #000;
  border-right: 1px solid #333;
}

.brand-logo {
  height: 70px;
  display: flex;
  align-items: center;
  padding: 0 20px;
  color: #e50914;
  font-weight: 900;
  font-size: 20px;
  letter-spacing: 1px;
  cursor: pointer;
}

.logo-icon {
  margin-right: 8px;
}

.side-menu {
  border-right: none;
  background-color: transparent;
}

.el-menu-item {
  color: #b3b3b3;
  border-radius: 4px;
  margin: 4px 12px;
  height: 48px;
}

.el-menu-item:hover {
  background-color: rgba(255, 255, 255, 0.1);
  color: #fff;
}

.el-menu-item.is-active {
  background-color: transparent;
  color: #fff;
  font-weight: bold;
  border-left: 3px solid #e50914;
}

.main-shell {
  min-width: 0;
  height: 100vh;
  overflow: hidden;
}

.top-header {
  height: auto;
  padding: 18px 24px 12px;
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.05);
}

.page-tip {
  margin: 0 0 6px;
  color: #e50914;
  font-size: 12px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.page-title {
  margin: 0;
  color: #fff;
  font-size: 24px;
}

.page-subtitle {
  margin: 6px 0 0;
  color: #9ca3af;
  font-size: 13px;
}

.content-area {
  padding: 14px 24px 20px;
  box-sizing: border-box;
  height: calc(100vh - 86px);
  overflow: hidden;
}

.assistant-stage {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
  min-height: 0;
}

.top-panels {
  display: grid;
  gap: 10px;
  flex: 0 0 auto;
}

.focus-card,
.prompt-panel,
.recent-panel,
.chat-card {
  border-radius: 18px;
  background-color: #1b1b1b;
  border: 1px solid rgba(255, 255, 255, 0.06);
}

.focus-card {
  padding: 12px 16px;
}

.focus-card--inline {
  display: flex;
  justify-content: space-between;
  gap: 14px;
  align-items: flex-start;
}

.focus-copy h2 {
  margin: 4px 0 6px;
  color: #fff;
  font-size: 16px;
  line-height: 1.3;
  word-break: break-word;
}

.focus-copy p {
  margin: 0;
  color: #c7cedc;
  line-height: 1.5;
  font-size: 12px;
  white-space: normal;
  word-break: break-word;
}

.focus-tag {
  color: #e50914;
  font-size: 12px;
}

.focus-actions {
  display: flex;
  gap: 10px;
  margin-top: 0;
  flex-wrap: wrap;
  flex-shrink: 0;
}

.prompt-panel,
.recent-panel {
  padding: 12px 14px;
}

.panel-head {
  margin-bottom: 8px;
  color: #d1d5db;
  font-size: 13px;
  font-weight: 700;
}

.quick-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.quick-chip {
  height: 30px;
  padding: 0 12px;
  border-radius: 999px;
  color: #f3d4d7;
  background-color: rgba(229, 9, 20, 0.08);
  border: 1px solid rgba(229, 9, 20, 0.16);
  font-size: 12px;
}

.quick-chip:hover {
  color: #fff;
  background-color: rgba(229, 9, 20, 0.18);
}

.recent-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(92px, 112px));
  gap: 8px;
}

.recent-card {
  border: none;
  padding: 8px;
  border-radius: 10px;
  background-color: rgba(255, 255, 255, 0.04);
  cursor: pointer;
  text-align: left;
  color: #fff;
}

.recent-card:hover {
  background-color: rgba(255, 255, 255, 0.08);
}

.recent-poster {
  width: 100%;
  aspect-ratio: 2 / 3;
  object-fit: cover;
  border-radius: 8px;
  background-color: #222;
}

.recent-card span {
  display: block;
  margin-top: 6px;
  font-size: 11px;
  line-height: 1.35;
}

.chat-card {
  flex: 1;
  min-height: 0;
  padding: 14px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.message-list {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding-right: 6px;
}

.message-row {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  margin-bottom: 12px;
}

.role-user {
  flex-direction: row-reverse;
}

.message-avatar {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 700;
  color: #fff;
  background-color: #e50914;
  flex-shrink: 0;
}

.role-user .message-avatar {
  background-color: #409eff;
}

.message-bubble {
  max-width: min(100%, 820px);
  padding: 12px 14px;
  border-radius: 16px;
  background-color: rgba(255, 255, 255, 0.05);
}

.role-user .message-bubble {
  background-color: rgba(64, 158, 255, 0.15);
}

.message-meta {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
  color: #9ca3af;
  font-size: 12px;
}

.message-meta strong {
  color: #fff;
}

.message-text {
  margin: 0;
  color: #eef2f7;
  line-height: 1.75;
  white-space: pre-wrap;
  word-break: break-word;
}

.source-list {
  margin-top: 10px;
  display: grid;
  gap: 8px;
}

.source-item {
  padding: 10px;
  border-radius: 12px;
  background-color: rgba(255, 255, 255, 0.04);
}

.source-head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  color: #fff;
  margin-bottom: 6px;
  font-size: 13px;
}

.source-item p {
  margin: 0;
  color: #c9ced8;
  line-height: 1.6;
  white-space: pre-wrap;
}

.source-actions {
  margin-top: 8px;
  display: flex;
  justify-content: space-between;
  gap: 12px;
  align-items: center;
  color: #8f98a8;
  font-size: 12px;
}

.loading-bubble {
  color: #d1d5db;
}

.composer {
  margin-top: 10px;
  padding-top: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
  flex: 0 0 auto;
}

.composer-footer {
  margin-top: 10px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

.composer-note {
  color: #8f98a8;
  font-size: 12px;
}

.composer-actions {
  display: flex;
  gap: 10px;
}

@media (max-width: 1100px) {
  .chat-card {
    min-height: auto;
  }
}

@media (max-width: 900px) {
  .rag-page {
    display: block;
  }

  .sidebar {
    width: 100% !important;
  }

  .top-header,
  .focus-card--inline,
  .focus-actions,
  .composer-footer {
    flex-direction: column;
    align-items: flex-start;
  }

  .content-area,
  .top-header {
    padding-left: 16px;
    padding-right: 16px;
  }

  .content-area {
    height: calc(100vh - 82px);
  }

  .recent-grid {
    grid-template-columns: repeat(auto-fit, minmax(92px, 1fr));
  }

  .focus-actions :deep(.el-button),
  .composer-actions :deep(.el-button) {
    flex: 1;
  }

  .composer-actions {
    width: 100%;
  }
}
</style>
