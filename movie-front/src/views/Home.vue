<template>
  <el-container class="app-wrapper">
    <el-aside width="220px" class="sidebar">
      <div class="brand-logo" @click="clearSearch">
        <span class="logo-icon">▶</span>
        <span class="logo-text">MOVIE ONLINE</span>
      </div>

      <el-menu default-active="1" class="side-menu" :router="false">
        <el-menu-item index="1" @click="clearSearch">
          <el-icon><HomeFilled /></el-icon>
          <span>首页推荐</span>
        </el-menu-item>
        <el-menu-item index="2" @click="$router.push('/library')">
          <el-icon><VideoCamera /></el-icon>
          <span>高分电影</span>
        </el-menu-item>
        <el-menu-item index="3" @click="$router.push('/rag')">
          <el-icon><ChatDotRound /></el-icon>
          <span>Movie 助手</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container class="main-container">
      <el-header :class="['top-header', { 'top-header--solid': isSearching }]">
        <div class="search-bar">
          <el-input
            v-model="searchKeyword"
            placeholder="搜索电影、导演、演员，回车开始搜索"
            class="search-input"
            clearable
            @keyup.enter="handleSearch"
            @clear="clearSearch"
          >
            <template #prefix>
              <el-icon><Search /></el-icon>
            </template>
          </el-input>
        </div>

        <div class="user-actions">
          <el-dropdown>
            <div class="avatar-wrapper">
              <span class="username">{{ currentUsername }}</span>
              <el-avatar :size="36" :src="currentAvatar" class="user-avatar">
                {{ currentAvatar ? '' : currentUsername.charAt(0).toUpperCase() }}
              </el-avatar>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item @click="showAvatarDialog = true">更换头像</el-dropdown-item>
                <el-dropdown-item @click="openTagDialog">修改偏好标签</el-dropdown-item>
                <el-dropdown-item divided @click="handleLogout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="content-area">
        <section v-if="isSearching" class="search-page">
          <div class="search-page-hero">
            <div>
              <p class="search-page-tag">Search Results</p>
              <h1 class="search-page-title">“{{ currentSearchText }}” 的搜索结果</h1>
              <p class="search-page-subtitle">
                为你找到 {{ searchResults.length }} 部相关电影，点击海报即可进入详情页。
              </p>
            </div>
            <el-button class="search-page-back" @click="clearSearch">返回推荐首页</el-button>
          </div>

          <div class="search-page-body">
            <el-skeleton :loading="searchLoading" animated>
              <template #default>
                <div v-if="searchResults.length > 0" class="search-grid">
                  <article
                    v-for="movie in searchResults"
                    :key="movie.mid"
                    class="search-card"
                    @click="goToDetail(movie.mid)"
                  >
                    <div class="search-card-poster">
                      <img :src="movie.image || defaultPoster" class="poster-image" />
                      <div class="overlay-info" v-if="movie.avgScore || movie.matchRate || movie.score">
                        <span class="score avg-score" v-if="movie.avgScore || movie.score">
                          猸?{{ movie.avgScore || movie.score }}
                        </span>
                        <span class="score-divider" v-if="(movie.avgScore || movie.score) && movie.matchRate">|</span>
                        <span class="score match-rate" v-if="movie.matchRate">
                          鉁?{{ Number(movie.matchRate).toFixed(1) }}%
                        </span>
                      </div>
                    </div>
                    <div class="search-card-body">
                      <span class="search-card-title" :title="movie.name">{{ movie.name }}</span>
                    </div>
                  </article>
                </div>

                <div v-else class="search-empty-state">
                  <el-empty description="没有找到相关电影，换个关键词试试吧" />
                  <el-button type="danger" plain @click="clearSearch">回到推荐首页</el-button>
                </div>
              </template>
            </el-skeleton>
          </div>
        </section>

        <template v-else>
          <el-carousel height="450px" class="hero-banner" indicator-position="none" arrow="hover">
            <el-carousel-item v-for="(banner, index) in bannerList" :key="index">
              <div class="banner-item" :style="{ backgroundImage: 'url(' + banner.image + ')' }">
                <div class="banner-overlay">
                  <div class="banner-content-box">
                    <h1 class="banner-title">{{ banner.title }}</h1>
                    <p class="banner-desc">{{ banner.desc }}</p>
                    <div class="banner-buttons">
                      <el-button size="large" class="play-btn" @click="handleQuickPlay(banner.title)">
                        <el-icon class="btn-icon"><VideoPlay /></el-icon> 播放
                      </el-button>
                      <el-button
                        color="rgba(109, 109, 110, 0.7)"
                        size="large"
                        class="info-btn"
                        @click="goToDetail(banner.mid)"
                      >
                        <el-icon class="btn-icon"><InfoFilled /></el-icon> 更多信息
                      </el-button>
                    </div>
                  </div>
                </div>
              </div>
            </el-carousel-item>
          </el-carousel>

          <div
            v-if="recommendSections.history && recommendSections.history.movies.length > 0"
            class="section-container"
          >
            <div class="section-header">
              <h2 class="section-title">
                {{ recommendSections.history.title }}
                <span class="sub-title">{{ recommendSections.history.subTitle }}</span>
              </h2>
            </div>

            <el-skeleton :loading="recommendSections.history.loading" animated>
              <template #default>
                <div class="horizontal-scroll-wrapper">
                  <div
                    v-for="movie in recommendSections.history.movies"
                    :key="movie.mid"
                    class="movie-card-horizontal"
                    @click="goToDetail(movie.mid)"
                  >
                    <div class="image-wrapper">
                      <img
                        :src="movie.image || defaultPoster"
                        class="poster-image"
                        loading="lazy"
                        @error="(e) => { e.target.onerror = null; e.target.src = defaultPoster }"
                      />
                    </div>
                    <div class="movie-info">
                      <span class="movie-name">{{ movie.name }}</span>
                    </div>
                  </div>
                </div>
              </template>
            </el-skeleton>
          </div>

          <div
            v-for="(section, key) in recommendSections"
            :key="key"
            v-show="key !== 'history' && (section.loading || section.movies.length > 0)"
            class="section-container"
          >
            <div class="section-header">
              <h2 class="section-title">
                {{ section.title }}
                <span v-if="section.subTitle" class="sub-title">{{ section.subTitle }}</span>
              </h2>
              <div class="scroll-controls">
                <el-button circle size="small" @click="scrollRow(key, -1)"><el-icon><ArrowLeft /></el-icon></el-button>
                <el-button circle size="small" @click="scrollRow(key, 1)"><el-icon><ArrowRight /></el-icon></el-button>
              </div>
            </div>

            <el-skeleton :loading="section.loading" animated>
              <template #template>
                <div class="horizontal-scroll-wrapper">
                  <div v-for="movie in section.movies" :key="movie.mid" class="movie-card-horizontal">
                    <el-skeleton-item variant="image" style="width: 100%; aspect-ratio: 2/3; border-radius: 6px;" />
                  </div>
                </div>
              </template>

              <template #default>
                <div class="horizontal-scroll-wrapper" :ref="el => scrollRefs[key] = el">
                  <div
                    v-for="(movie, index) in section.movies"
                    :key="movie.mid"
                    class="movie-card-horizontal"
                    @click="goToDetail(movie.mid)"
                  >
                    <div v-if="key === 'hot'" class="rank-badge">{{ index + 1 }}</div>

                    <div class="image-wrapper">
                      <img
                        :src="movie.image || defaultPoster"
                        class="poster-image"
                        loading="lazy"
                        @error="(e) => { e.target.onerror = null; e.target.src = defaultPoster }"
                      />

                      <div class="overlay-info" v-if="movie.avgScore || movie.score || (key === 'feed' && movie.matchRate)">
                        <span class="score avg-score" v-if="movie.avgScore || movie.score">
                          猸?{{ movie.avgScore || movie.score }}
                        </span>
                        <span
                          v-if="(movie.avgScore || movie.score) && movie.matchRate && key === 'feed'"
                          class="score-divider"
                        >
                          |
                        </span>
                        <span v-if="movie.matchRate && key === 'feed'" class="score match-rate">
                          鉁?{{ Number(movie.matchRate).toFixed(1) }}%
                        </span>
                      </div>
                    </div>

                    <div class="movie-info">
                      <span class="movie-name" :title="movie.name">{{ movie.name }}</span>
                    </div>
                  </div>
                </div>
              </template>
            </el-skeleton>
          </div>
        </template>
      </el-main>
    </el-container>

    <el-dialog
      v-model="showTagDialog"
      title="开启你的专属影院"
      width="500px"
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      :show-close="false"
      destroy-on-close
    >
      <div class="tags-desc">选择至少 3 个标签，让我们为你生成更精准的推荐。</div>
      <div class="tags-container">
        <el-check-tag
          v-for="tag in availableGenres"
          :key="tag"
          :checked="selectedGenres.includes(tag)"
          class="custom-tag"
          @change="toggleGenre(tag)"
        >
          {{ tag }}
        </el-check-tag>
      </div>
      <template #footer>
        <el-button type="primary" :disabled="selectedGenres.length < 3" @click="submitGenres">
          开启推荐之旅（已选 {{ selectedGenres.length }}）
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="showAvatarDialog" title="选择你的头像" width="450px" destroy-on-close>
      <div class="avatar-grid">
        <div
          v-for="(url, index) in presetAvatars"
          :key="index"
          class="avatar-option"
          :style="{
            border: tempSelectedAvatar === url ? '3px solid #E50914' : '3px solid transparent'
          }"
          @click="tempSelectedAvatar = url"
        >
          <el-avatar :size="60" :src="url" />
        </div>
      </div>
      <template #footer>
        <el-button @click="showAvatarDialog = false">取消</el-button>
        <el-button type="primary" @click="submitAvatar">确认更换</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ArrowLeft,
  ArrowRight,
  ChatDotRound,
  HomeFilled,
  InfoFilled,
  Search,
  VideoCamera,
  VideoPlay
} from '@element-plus/icons-vue'
import request from '../utils/request'
import defaultPosterImg from '/src/assets/default_poster.jpg'

const router = useRouter()
const defaultPoster = defaultPosterImg
const currentUsername = localStorage.getItem('currentUsername') || 'default'
const genreStorageKey = `userGenres_${currentUsername}`

const currentAvatar = ref(localStorage.getItem('userAvatar') || '')
const showAvatarDialog = ref(false)
const tempSelectedAvatar = ref('')
const showTagDialog = ref(false)
const searchKeyword = ref('')
const isSearching = ref(false)
const searchLoading = ref(false)
const searchResults = ref([])
const currentSearchText = ref('')
const selectedGenres = ref([])
const scrollRefs = reactive({})

const presetAvatars = [
  'https://cube.elemecdn.com/0/88/03b0d39583f48206768a7534e55bcpng.png',
  'https://cube.elemecdn.com/3/7c/3ea6beec64369c2642b92c6726f1epng.png',
  '/src/assets/1.jpg',
  '/src/assets/2.jpg',
  '/src/assets/3.jpg',
  '/src/assets/4.jpg'
]

const availableGenres = [
  'Western',
  'Crime',
  'Drama',
  'Thriller',
  'Documentary',
  'Romance',
  'Music',
  'Animation',
  'War',
  'Fantasy',
  'Comedy',
  'Adventure',
  'Action',
  'Mystery',
  'Horror',
  'Sci-Fi'
]

const bannerList = ref([
  {
    mid: 1001,
    title: '流浪地球 2',
    desc: '人类的勇气与坚毅，将照亮宇宙深空。',
    image: '/src/assets/earth2.png'
  },
  {
    mid: 1002,
    title: '星际穿越 Interstellar',
    desc: '爱是唯一可以超越时间与空间的事物。',
    image: 'https://image.tmdb.org/t/p/original/rAiYTfKGqDCRIIqo664sY9XZIvQ.jpg'
  }
])

const recommendSections = reactive({
  history: {
    title: '最近看过',
    subTitle: '接着上次的精彩继续',
    movies: [],
    loading: true
  },
  feed: {
    title: '猜你喜欢',
    subTitle: '为你实时深度定制',
    movies: [],
    loading: true
  },
  recent: {
    title: '近期热搜',
    subTitle: '大家最近都在看',
    movies: [],
    loading: true
  },
  hot: {
    title: '历史 Top10',
    subTitle: '不可错过的经典',
    movies: [],
    loading: true
  }
})

const goToDetail = (mid) => {
  router.push(`/movie/${mid}`)
}

const handleQuickPlay = (movieName) => {
  if (!movieName) return
  const keyword = `${movieName} 电影 预告`
  const url = `https://search.bilibili.com/all?keyword=${encodeURIComponent(keyword)}`
  window.open(url, '_blank')
}

const submitAvatar = () => {
  if (!tempSelectedAvatar.value) return

  request.post('/user/updateAvatar', { avatar: tempSelectedAvatar.value }).then(() => {
    ElMessage.success('头像更新成功')
    currentAvatar.value = tempSelectedAvatar.value
    localStorage.setItem('userAvatar', tempSelectedAvatar.value)
    showAvatarDialog.value = false
  }).catch(() => {
    ElMessage.error('头像更新失败，请重试')
  })
}

const handleSearch = () => {
  const keyword = searchKeyword.value.trim()
  if (!keyword) {
    clearSearch()
    return
  }

  isSearching.value = true
  searchLoading.value = true
  currentSearchText.value = keyword
  window.scrollTo({ top: 0, behavior: 'smooth' })

  request.get(`/search/text?query=${keyword}&size=24`).then((res) => {
    searchResults.value = res.data || []
    sessionStorage.setItem('movie_search_state', JSON.stringify({
      keyword,
      results: searchResults.value
    }))
  }).catch(() => {
    ElMessage.error('搜索服务开小差了，请稍后再试')
    searchResults.value = []
  }).finally(() => {
    searchLoading.value = false
  })
}

const clearSearch = () => {
  isSearching.value = false
  searchKeyword.value = ''
  currentSearchText.value = ''
  searchResults.value = []
  sessionStorage.removeItem('movie_search_state')
}

const scrollRow = (key, direction) => {
  const container = scrollRefs[key]
  if (container) {
    container.scrollBy({ left: direction * 800, behavior: 'smooth' })
  }
}

const toggleGenre = (genre) => {
  const index = selectedGenres.value.indexOf(genre)
  if (index > -1) {
    selectedGenres.value.splice(index, 1)
  } else {
    selectedGenres.value.push(genre)
  }
}

const submitGenres = () => {
  request.post('/user/updatePrefs', selectedGenres.value).then(() => {
    showTagDialog.value = false
    ElMessage.success('偏好已同步，正在生成你的专属推荐')
    localStorage.setItem(genreStorageKey, JSON.stringify(selectedGenres.value))
    fetchAllData()
  }).catch(() => {
    ElMessage.error('偏好保存失败，请重试')
  })
}

const fetchAllData = () => {
  const savedGenres = JSON.parse(localStorage.getItem(genreStorageKey)) || ['Action']
  const targetGenre = savedGenres[0]

  request.get('/user/history/list').then((res) => {
    recommendSections.history.movies = res.data || []
    recommendSections.history.loading = false
  }).catch(() => {
    recommendSections.history.loading = false
  })

  request.get(`/recommend/feed?prefGenre=${targetGenre}`).then((res) => {
    recommendSections.feed.movies = res.data || []
    recommendSections.feed.loading = false
  }).catch(() => {
    recommendSections.feed.loading = false
  })

  request.get('/recommend/recent').then((res) => {
    recommendSections.recent.movies = res.data || []
    recommendSections.recent.loading = false
  }).catch(() => {
    recommendSections.recent.loading = false
  })

  request.get('/recommend/hot').then((res) => {
    recommendSections.hot.movies = (res.data || []).slice(0, 10)
    recommendSections.hot.loading = false
  }).catch(() => {
    recommendSections.hot.loading = false
  })

  savedGenres.forEach((genre) => {
    const trackKey = `genre_${genre}`
    recommendSections[trackKey] = {
      title: `${genre} 精选`,
      subTitle: '为你定制的分类片单',
      movies: [],
      loading: true
    }

    request.get(`/recommend/genres?genre=${genre}`).then((res) => {
      recommendSections[trackKey].movies = (res.data || []).slice(0, 15)
      recommendSections[trackKey].loading = false
    }).catch(() => {
      recommendSections[trackKey].loading = false
    })
  })
}

const handleLogout = () => {
  localStorage.removeItem('token')
  localStorage.removeItem('currentUsername')
  sessionStorage.removeItem('movie_search_state')
  router.push('/login')
  ElMessage.success('已退出登录')
}

const openTagDialog = () => {
  const savedGenres = localStorage.getItem(genreStorageKey)
  selectedGenres.value = savedGenres ? JSON.parse(savedGenres) : []
  showTagDialog.value = true
}

onMounted(() => {
  const savedGenres = localStorage.getItem(genreStorageKey)
  if (!savedGenres) {
    showTagDialog.value = true
  } else {
    selectedGenres.value = JSON.parse(savedGenres)
    fetchAllData()
  }

  const savedState = sessionStorage.getItem('movie_search_state')
  if (savedState) {
    const state = JSON.parse(savedState)
    searchKeyword.value = state.keyword
    currentSearchText.value = state.keyword
    searchResults.value = state.results
    isSearching.value = true
  }
})
</script>

<style scoped>
.app-wrapper {
  height: 100vh;
  background-color: #141414;
}

.sidebar {
  background-color: #000;
  border-right: 1px solid #333;
  display: flex;
  flex-direction: column;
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
  flex: 1;
  background-color: transparent;
}

.el-menu-item {
  color: #b3b3b3;
  border-radius: 4px;
  margin: 4px 12px;
  height: 48px;
  line-height: 48px;
  font-size: 15px;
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

.top-header {
  background-image: linear-gradient(to bottom, rgba(0, 0, 0, 0.75) 10%, rgba(0, 0, 0, 0));
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 40px;
  height: 70px;
  position: absolute;
  top: 0;
  right: 0;
  left: 220px;
  z-index: 100;
}

.top-header--solid {
  background: rgba(12, 12, 12, 0.92);
  backdrop-filter: blur(14px);
  border-bottom: 1px solid rgba(255, 255, 255, 0.06);
}

.search-bar {
  width: 360px;
}

:deep(.search-input .el-input__wrapper) {
  border-radius: 999px;
  background-color: rgba(0, 0, 0, 0.75);
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.08);
}

:deep(.search-input .el-input__inner) {
  color: white;
}

.avatar-wrapper {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}

.username {
  color: white;
  font-weight: bold;
}

.user-avatar {
  background-color: #409eff;
}

.content-area {
  padding: 0;
  overflow-y: auto;
  overflow-x: hidden;
}

.search-page {
  min-height: 100vh;
  padding: 110px 40px 48px;
  background:
    radial-gradient(circle at top left, rgba(229, 9, 20, 0.18), transparent 25%),
    linear-gradient(180deg, #121212 0%, #171717 100%);
}

.search-page-hero {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  align-items: flex-end;
  margin-bottom: 28px;
}

.search-page-tag {
  margin: 0 0 10px;
  color: #ff9d7d;
  text-transform: uppercase;
  letter-spacing: 0.16em;
  font-size: 12px;
}

.search-page-title {
  margin: 0;
  color: #fff;
  font-size: clamp(28px, 4vw, 42px);
}

.search-page-subtitle {
  margin: 10px 0 0;
  color: #9ea8bb;
  line-height: 1.7;
}

.search-page-back {
  border-color: rgba(255, 255, 255, 0.12);
  background-color: rgba(255, 255, 255, 0.04);
  color: #fff;
}

.search-results-shell {
  border-radius: 28px;
  padding: 28px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid rgba(255, 255, 255, 0.05);
  box-shadow: 0 18px 45px rgba(0, 0, 0, 0.24);
}

.search-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  gap: 24px 20px;
}

.search-card {
  border-radius: 18px;
  padding: 12px;
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid rgba(255, 255, 255, 0.05);
  cursor: pointer;
  transition: transform 0.22s ease, background-color 0.22s ease;
}

.search-card:hover {
  transform: translateY(-4px);
  background: rgba(255, 255, 255, 0.07);
}

.search-card-poster,
.image-wrapper {
  position: relative;
  width: 100%;
  aspect-ratio: 2 / 3;
  border-radius: 12px;
  overflow: hidden;
  background-color: #222;
}

.poster-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.3s ease;
}

.search-card:hover .poster-image,
.movie-card-horizontal:hover .poster-image {
  transform: scale(1.05);
}

.search-card-body {
  padding-top: 12px;
}

.search-card-title,
.movie-name {
  display: block;
  color: #e5e5e5;
  font-size: 14px;
  font-weight: bold;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.search-empty-state {
  min-height: 420px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  align-items: center;
  justify-content: center;
}

.hero-banner {
  margin-bottom: 20px;
}

.banner-item {
  width: 100%;
  height: 100%;
  background-size: cover;
  background-position: center 20%;
  position: relative;
}

.banner-overlay {
  position: absolute;
  bottom: 0;
  left: 0;
  width: 100%;
  height: 80%;
  background: linear-gradient(to top, #141414 0%, transparent 100%);
  display: flex;
  align-items: flex-end;
  padding: 0 40px 40px;
  box-sizing: border-box;
}

.banner-content-box {
  width: 50%;
}

.banner-title {
  color: #fff;
  font-size: clamp(24px, 4vw, 48px);
  font-weight: 900;
  margin: 0 0 15px;
  text-shadow: 2px 2px 4px rgba(0, 0, 0, 0.45);
}

.banner-desc {
  color: #fff;
  font-size: 18px;
  margin: 0 0 25px;
  text-shadow: 2px 2px 4px rgba(0, 0, 0, 0.45);
}

.btn-icon {
  margin-right: 8px;
  font-size: 20px;
}

.play-btn {
  font-weight: bold;
  background-color: #fff;
  color: #000;
  border: none;
  font-size: 16px;
  padding: 0 30px;
}

.play-btn:hover {
  background-color: rgba(255, 255, 255, 0.75);
}

.info-btn {
  border: none;
  font-weight: bold;
  color: white;
}

.section-container {
  padding: 0 40px;
  margin-bottom: 35px;
}

.section-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  margin-bottom: 15px;
}

.section-title {
  font-size: 20px;
  font-weight: bold;
  color: #e5e5e5;
  margin: 0;
}

.sub-title {
  font-size: 14px;
  color: #808080;
  margin-left: 10px;
  font-weight: normal;
}

.scroll-controls .el-button {
  background-color: rgba(0, 0, 0, 0.5);
  border: 1px solid rgba(255, 255, 255, 0.2);
  color: white;
}

.scroll-controls .el-button:hover {
  background-color: #fff;
  color: #000;
}

.horizontal-scroll-wrapper {
  display: flex;
  overflow-x: auto;
  gap: 15px;
  padding-bottom: 10px;
  scroll-behavior: smooth;
  scroll-snap-type: x mandatory;
  align-items: flex-start;
}

.horizontal-scroll-wrapper::-webkit-scrollbar {
  display: none;
}

.movie-card-horizontal {
  flex: 0 0 clamp(120px, 12vw, 200px);
  width: clamp(120px, 12vw, 200px);
  max-width: 180px;
  cursor: pointer;
  position: relative;
  scroll-snap-align: start;
}

.rank-badge {
  position: absolute;
  top: -10px;
  left: -10px;
  font-size: 60px;
  font-weight: 900;
  color: #000;
  -webkit-text-stroke: 2px #fff;
  z-index: 10;
  text-shadow: 2px 2px 4px rgba(0, 0, 0, 0.5);
  pointer-events: none;
}

.overlay-info {
  position: absolute;
  bottom: 8px;
  right: 8px;
  background-color: rgba(0, 0, 0, 0.85);
  backdrop-filter: blur(4px);
  padding: 4px 8px;
  border-radius: 6px;
  display: flex;
  align-items: center;
  gap: 6px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.5);
  border: 1px solid rgba(255, 255, 255, 0.1);
}

.score {
  font-weight: bold;
  font-size: 12px;
  display: flex;
  align-items: center;
}

.avg-score {
  color: #f5c518;
}

.score-divider {
  color: #666;
  font-size: 10px;
}

.match-rate {
  color: #46d369;
  text-shadow: 0 0 5px rgba(70, 211, 105, 0.3);
}

.movie-info {
  padding-top: 8px;
  width: 100%;
  overflow: hidden;
}

.tags-desc {
  margin-bottom: 20px;
  color: #666;
}

.tags-container {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.custom-tag {
  padding: 8px 16px;
  font-size: 14px;
}

.avatar-grid {
  display: flex;
  gap: 15px;
  flex-wrap: wrap;
  justify-content: center;
}

.avatar-option {
  border-radius: 50%;
  cursor: pointer;
  padding: 2px;
}

@media (max-width: 900px) {
  .app-wrapper {
    display: block;
    height: auto;
  }

  .sidebar {
    width: 100% !important;
  }

  .top-header {
    left: 0;
    padding: 0 16px;
  }

  .search-bar {
    width: 100%;
    max-width: 260px;
  }

  .search-page {
    padding: 96px 16px 32px;
  }

  .search-page-hero {
    flex-direction: column;
    align-items: flex-start;
  }

  .search-results-shell,
  .section-container,
  .banner-overlay {
    padding-left: 16px;
    padding-right: 16px;
  }

  .search-grid {
    grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  }

  .banner-content-box {
    width: 100%;
  }
}
</style>
