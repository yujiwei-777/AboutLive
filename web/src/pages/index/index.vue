<script setup>
import { ref, onMounted } from 'vue'
import { Aperture, Plus, Bookmark, MessageCircle, X, Search, LogOut, Trash2, CloudSun, ImagePlus } from 'lucide-vue-next'
import { request, demo, compress } from '../../api'
import Campus from '../../Campus.vue'

const user = ref(null), posts = ref([]), scope = ref('all'), search = ref('')
const tabs = { all: '广场', saved: '我的收藏', mine: '我的发布' }
const modal = ref(''), busy = ref(false), more = ref(false), loading = ref(false)
const name = ref(''), password = ref(''), content = ref(''), topic = ref('校园随拍'), cover = ref('')
const selected = ref(null), comments = ref([]), reply = ref(''), error = ref('')
const city = ref(''), weather = ref('')
let queryId = 0, timer

function notify(e) {
  if (e.status === 401 && modal.value !== '登录') {
    user.value = null
    modal.value = '登录'
    scope.value = 'all'
    posts.value = []
  }
  error.value = e.message === 'Failed to fetch' ? '网络连接失败，请稍后重试' : e.message
  clearTimeout(timer)
  timer = setTimeout(() => error.value = '', 3500)
}

async function act(task) {
  if (busy.value) return
  busy.value = true
  try { await task() } catch (e) { notify(e) } finally { busy.value = false }
}

async function load(append = false) {
  const id = ++queryId
  loading.value = true
  const query = new URLSearchParams({ q: search.value, scope: scope.value })
  if (append && posts.value.length) query.set('before', posts.value.at(-1).id)
  try {
    const rows = await request('/posts?' + query)
    if (id !== queryId) return
    posts.value = append ? posts.value.concat(rows) : rows
    more.value = rows.length === 12
  } catch (e) {
    if (id === queryId) notify(e)
  } finally { if (id === queryId) loading.value = false }
}

onMounted(async () => {
  try { user.value = await request('/me') } catch (e) { notify(e) }
  await load()
})

function changeTab(key) {
  if (!user.value && key !== 'all') return modal.value = '登录'
  scope.value = key
  search.value = ''
  posts.value = []
  load()
}

async function submit() {
  if (modal.value === '发布动态') {
    if (!content.value.trim()) throw Error('请填写动态内容')
    await request('/posts', 'POST', { content: content.value.trim(), topic: topic.value, cover: cover.value })
    content.value = cover.value = ''
  } else {
    user.value = await request(modal.value === '登录' ? '/login' : '/register', 'POST', { name: name.value, password: password.value })
    password.value = ''
  }
  modal.value = ''
  changeTab('all')
}

async function logout() {
  await request('/logout', 'POST')
  user.value = null
  name.value = content.value = cover.value = reply.value = ''
  changeTab('all')
}

async function favorite(p) {
  if (!user.value) return modal.value = '登录'
  await request(`/posts/${p.id}/favorite`, p.saved ? 'DELETE' : 'PUT')
  p.saved = !p.saved
  if (scope.value === 'saved') await load()
}

async function discuss(p) {
  comments.value = await request(`/posts/${p.id}/comments`)
  selected.value = p
  reply.value = ''
  modal.value = '评论'
}

async function send() {
  if (!user.value) return modal.value = '登录'
  if (!reply.value.trim()) return
  const p = selected.value
  await request(`/posts/${p.id}/comments`, 'POST', { content: reply.value.trim() })
  comments.value.push({ author: user.value.name, content: reply.value.trim() })
  p.count = comments.value.length
  reply.value = ''
}

async function remove(p) {
  if (!window.confirm('确定删除这条动态和全部评论？')) return
  await request(`/posts/${p.id}`, 'DELETE')
  await load()
}

async function forecast() {
  weather.value = ''
  const res = await fetch('/campus/weather?location=' + encodeURIComponent(city.value.trim()))
  if (!res.ok) throw Error('天气服务暂不可用')
  weather.value = (await res.json()).summary
}

function image(p) {
  return p.cover.startsWith('data:') ? p.cover : `./static/${p.cover}.jpg`
}

function upload() {
  const picker = document.createElement('input')
  picker.type = 'file'
  picker.accept = 'image/*'
  picker.onchange = () => act(async () => { cover.value = await compress(picker.files[0]) })
  picker.click()
}
</script>

<template>
  <main>
    <header>
      <strong><Aperture :size="30"/>AboutLive</strong>
      <small v-if="demo">本地演示</small>
      <button v-else title="天气" @click="modal='天气'"><CloudSun/></button>
      <button v-if="!demo" :title="user ? '退出登录' : '登录'" @click="user ? act(logout) : modal='登录'">
        {{ user?.name || '登录' }}<LogOut v-if="user" :size="17"/>
      </button>
      <button class="primary" @click="modal=user ? '发布动态' : '登录'"><Plus :size="18"/>发布</button>
    </header>
    <Campus :key="user?.id || 0" :user="user" @login="modal='登录'" @refresh="load()"
      @draft="text=>{content=text;modal='发布动态'}"/>
    <section class="tools">
      <nav><button v-for="(label,key) in tabs" :key="key" :class="{active:scope===key}" @click="changeTab(key)">{{ label }}</button></nav>
      <div class="search"><Search :size="18"/><input v-model="search" placeholder="搜索内容、话题或作者" @input="load()"/>
        <button v-if="search" title="清空" @click="search='';load()"><X :size="16"/></button>
      </div>
    </section>
    <section class="feed">
      <article v-for="p in posts" :key="p.id">
        <img v-if="p.cover" :src="image(p)" :alt="p.topic" @click="selected=p;modal='查看图片'"/>
        <div class="body">
          <button class="topic" @click="search=p.topic;load()"># {{ p.topic }}</button>
          <p>{{ p.content }}</p>
          <footer><b>{{ p.author.slice(0,1) }}</b><span>{{ p.author }}</span>
            <button v-if="p.mine" title="删除" @click="act(()=>remove(p))"><Trash2 :size="18"/></button>
            <button title="评论" @click="act(()=>discuss(p))"><MessageCircle :size="19"/>{{ p.count }}</button>
            <button :title="p.saved?'取消收藏':'收藏'" @click="act(()=>favorite(p))"><Bookmark :size="20" :fill="p.saved?'#17745e':'none'"/></button>
          </footer>
        </div>
      </article>
    </section>
    <div v-if="!posts.length && !loading" class="empty">暂无动态<button @click="changeTab('all')">返回广场</button></div>
    <button v-if="more" class="more" :disabled="loading" @click="load(true)">加载更多</button>
    <aside v-if="demo">演示数据仅保存在当前浏览器</aside>
    <div v-if="modal" class="mask" @click.self="modal=''">
      <section class="dialog" :class="{large:modal==='查看图片'}">
        <h3>{{ modal }}<button title="关闭" @click="modal='' ; password='' "><X/></button></h3>
        <img v-if="modal==='查看图片'" :src="image(selected)"/>
        <template v-else-if="modal==='评论'">
          <p>{{ selected.content }}</p>
          <div v-for="(c,i) in comments" :key="i" class="reply"><strong>{{ c.author }}</strong> {{ c.content }}</div>
          <input v-model="reply" maxlength="200" placeholder="留下你的想法" @confirm="act(send)"/>
          <button class="primary" :disabled="busy||!reply.trim()" @click="act(send)">发送</button>
        </template>
        <template v-else-if="modal==='天气'">
          <input v-model="city" placeholder="城市" @confirm="act(forecast)"/><p>{{ weather }}</p>
          <button class="primary" :disabled="busy||!city.trim()" @click="act(forecast)">查询</button>
        </template>
        <template v-else-if="modal==='发布动态'">
          <textarea v-model="content" maxlength="500" placeholder="今天发生了什么？"/>
          <input v-model="topic" maxlength="20" placeholder="话题"/>
          <button @click="upload"><ImagePlus/>添加图片</button>
          <img v-if="cover" :src="cover"/><button v-if="cover" @click="cover=''">移除图片</button>
          <button class="primary" :disabled="busy||!content.trim()||!topic.trim()" @click="act(submit)">发布动态</button>
        </template>
        <template v-else>
          <input v-model="name" maxlength="20" placeholder="昵称（2 至 20 位中英文、数字或下划线）"/>
          <input v-model="password" password placeholder="密码（至少 8 位）" @confirm="act(submit)"/>
          <button class="primary" :disabled="busy" @click="act(submit)">{{ modal }}</button>
          <button @click="modal=modal==='登录'?'注册':'登录'">{{ modal==='登录'?'注册新账号':'已有账号，去登录' }}</button>
        </template>
      </section>
    </div>
    <div v-if="error" class="toast" role="alert">{{ error }}</div>
  </main>
</template>
