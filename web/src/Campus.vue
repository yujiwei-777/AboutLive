<script setup>
import { ref, onMounted, onUnmounted, nextTick } from 'vue'
import { CalendarDays, Zap, MessagesSquare, Sparkles, ShieldCheck, X, ArrowLeft } from 'lucide-vue-next'
import { demo, request } from './api'

const props = defineProps(['user'])
const emit = defineEmits(['login','refresh','draft'])
const options = { 课表:CalendarDays, 电费:Zap, 私聊:MessagesSquare, AI:Sparkles, 管理:ShieldCheck }
const tab = ref(''), admin = ref(demo), busy = ref(false), error = ref('')
const student = ref(''), password = ref(''), picture = ref(''), buildings = ref([])
const building = ref(''), room = ref(''), balance = ref(null)
const prompt = ref(''), answer = ref(''), report = ref(null)
const contacts = ref([]), peer = ref(null), messages = ref([]), text = ref(''), thread = ref(null)
const roomKey = `aboutlive.room.${demo?'demo':props.user?.id}`
let poll, revision = 0

onMounted(async () => {
  if (props.user && !demo) admin.value = await request('/admin/access').catch(()=>false)
})
onUnmounted(close)

function close() {
  revision++
  clearTimeout(poll)
  tab.value = password.value = student.value = picture.value = error.value = text.value = ''
  peer.value = balance.value = null
  messages.value = []
}

async function run(task) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try { await task() } catch (e) {
    if (e.status === 401) { close(); emit('login') }
    else error.value = e.message
  } finally { busy.value = false }
}

async function campus(path, data) {
  const response = await fetch('/campus/' + path, {
    method:data?'POST':'GET',headers:{'Content-Type':'application/json'},body:JSON.stringify(data),
    signal:AbortSignal.timeout(100000)
  })
  const result = await response.json().catch(()=>null)
  if (!response.ok || !result) throw Error(result?.detail || '校园服务未启动')
  return result
}

async function open(key) {
  if (!props.user) return emit('login')
  close()
  tab.value = key
  if (key === '私聊') contacts.value = await request('/messages')
  if (key === '管理') report.value = await request('/admin')
  if (key === '电费') {
    buildings.value = demo ? ['示例楼'] : await campus('buildings')
    const saved = JSON.parse(localStorage.getItem(roomKey) || '{}')
    building.value = saved.building || buildings.value[0]
    room.value = saved.room || (demo ? '101' : '')
  }
}

async function schedule() {
  const current = revision
  const result = campus('timetable',{username:student.value.trim(),password:password.value})
  password.value = ''
  const data = await result
  if (current===revision) picture.value = data.image
}

function importImage() {
  const picker = document.createElement('input')
  picker.type = 'file'
  picker.accept = 'image/png,image/jpeg'
  picker.onchange = () => {
    const file = picker.files[0]
    if (!file || !['image/jpeg','image/png'].includes(file.type) || file.size>8000000) {
      error.value='请选择 8 MB 以内的 PNG 或 JPEG 图片'
      return
    }
    const reader = new FileReader()
    reader.onload = () => { picture.value=reader.result }
    reader.readAsDataURL(file)
  }
  picker.click()
}

async function electricity() {
  balance.value = null
  balance.value = demo ? {main:'42.6 度',ac:'18.2 度'} : await campus('electricity',{building:building.value,room:room.value.trim()})
}

function saveRoom(save) {
  if (save) {
    if (!/^[a-zA-Z0-9-]{1,12}$/.test(room.value.trim())) throw Error('请检查宿舍号')
    localStorage.setItem(roomKey,JSON.stringify({building:building.value,room:room.value.trim()}))
  } else {
    localStorage.removeItem(roomKey)
    room.value = ''
    balance.value = null
  }
  uni.showToast({title:save?'已设为本机默认宿舍':'已解除绑定',icon:'none'})
}

async function generate() {
  answer.value = demo ? '晚风吹过操场，今天的故事停在了最后一抹霞光里。' : (await campus('ai',{prompt:prompt.value.trim()})).content
}

async function refreshChat(version) {
  clearTimeout(poll)
  const url = '/messages/' + peer.value.id
  const after = messages.value.at(-1)?.id || 0
  const rows = await request(`${url}?after=${after}`)
  if (version !== revision) return
  if (rows.length) {
    messages.value.push(...rows)
    await nextTick()
    if (thread.value) thread.value.scrollTop = thread.value.scrollHeight
    await request(`${url}/read/${rows.at(-1).id}`, 'PUT')
  }
  if (!demo && version===revision) poll = setTimeout(()=>{
    if (version===revision) refreshChat(version).catch(e=>error.value=e.message)
  },rows.length===100 ? 0 : 3500)
}

async function send() {
  if (!text.value.trim()) return
  const version = ++revision
  clearTimeout(poll)
  await request('/messages/'+peer.value.id,'POST',{content:text.value.trim()})
  text.value=''
  if (revision===version) await refreshChat(version)
}

async function review(item, comment=false) {
  if (comment && !window.confirm('删除这条评论？')) return
  if (comment) await request('/admin/comments/'+item.id,'DELETE')
  else await request(`/admin/posts/${item.id}?hide=${!item.hidden}`,'PUT')
  report.value=await request('/admin')
  emit('refresh')
}
</script>

<template>
  <div class="campus-tools">
    <template v-for="(icon,key) in options" :key="key">
      <button v-if="key!=='管理'||admin" :disabled="busy" @click="run(()=>open(key))"><component :is="icon" :size="18"/>{{ key }}</button>
    </template>
  </div>
  <div v-if="tab" class="mask" @click.self="close">
    <section class="dialog" :class="{large:picture || tab==='管理'}">
      <h3><button v-if="peer" title="返回" @click="run(()=>open('私聊'))"><ArrowLeft/></button>{{ peer?.name || tab }}
        <small v-if="demo">{{ tab==='AI'?'示例文案':tab==='私聊'?'本地模拟会话':'模拟数据' }}</small>
        <button title="关闭" @click="close"><X/></button>
      </h3>
      <template v-if="tab==='课表'">
        <img v-if="picture" :src="picture" alt="我的课表"/>
        <template v-else-if="!demo">
          <input v-model="student" placeholder="学号" maxlength="24"/>
          <input v-model="password" password placeholder="教务密码（仅本次查询）" maxlength="128"/>
          <button class="primary" :disabled="busy||!student||!password" @click="run(schedule)">查询课表</button>
        </template>
        <template v-else><div v-for="line in ['周一  08:00   移动互联网实践','周二  10:00   数据库原理','周四  14:00   软件工程']" :key="line" class="entry">{{ line }}</div></template>
        <button @click="importImage">导入课表截图</button>
      </template>
      <template v-if="tab==='电费'">
        <select v-model="building" @change="balance=null"><option v-for="b in buildings" :key="b">{{ b }}</option></select>
        <input v-model="room" maxlength="12" placeholder="宿舍号" @input="balance=null"/>
        <p v-if="balance">主电表 {{ balance.main }} · 空调 {{ balance.ac }}</p>
        <button class="primary" :disabled="busy||!room.trim()||!building" @click="run(electricity)">查询剩余电量</button>
        <button :disabled="!room.trim()||!building" @click="run(()=>saveRoom(true))">设为本机默认宿舍</button>
        <button @click="run(()=>saveRoom(false))">解除绑定</button>
      </template>
      <template v-if="tab==='AI'">
        <textarea v-model="prompt" maxlength="1500" placeholder="想写点什么？"/>
        <button class="primary" :disabled="busy||!prompt.trim()" @click="run(generate)">生成文案</button>
        <p v-if="answer">{{ answer }}</p>
        <button v-if="answer" @click="emit('draft',answer.slice(0,500));close()">填入发布框（最多 500 字）</button>
      </template>
      <template v-if="tab==='私聊'">
        <template v-if="!peer">
          <p v-if="!contacts.length&&!busy">暂无其他注册用户</p>
          <button v-for="c in contacts" :key="c.id" @click="peer=c;run(()=>refreshChat(++revision))">{{ c.name }} {{ c.unread ? `(${c.unread} 未读)` : '' }}</button>
        </template>
        <template v-else>
          <div ref="thread" class="thread"><div v-for="m in messages" :key="m.id" :class="{mine:m.mine}">{{ m.content }}</div></div>
          <input v-model="text" placeholder="输入消息" maxlength="500" @confirm="run(send)"/>
          <button class="primary" :disabled="busy||!text.trim()" @click="run(send)">发送</button>
        </template>
      </template>
      <template v-if="tab==='管理'&&report">
        <strong>{{ report.members }} 位用户 · {{ report.posts.length }} 条动态 · {{ report.comments.length }} 条评论</strong>
        <div v-for="p in report.posts" :key="p.id" class="entry"><span>{{ p.author }} · {{ p.content }}</span><button @click="run(()=>review(p))">{{ p.hidden?'恢复':'隐藏' }}</button></div>
        <div v-for="c in report.comments" :key="'c'+c.id" class="entry"><span>{{ c.author }} · {{ c.content }}</span><button @click="run(()=>review(c,true))">删除评论</button></div>
      </template>
      <small v-if="busy">处理中…</small><p v-if="error" role="alert">{{ error }}</p>
    </section>
  </div>
</template>

<style>
.campus-tools,.entry {display:flex;align-items:center;gap:18px;border-bottom:1px solid #dee6e2;padding:8px 0;color:#256053}
.entry {justify-content:space-between;overflow-wrap:anywhere}
.entry uni-button {flex-shrink:0}
.dialog select {height:44px;border:1px solid #dce3e0;font:inherit;background:white;color:#203d35}
.thread {overflow:auto;max-height:40vh;display:flex;flex-direction:column;gap:10px}
.thread div {align-self:flex-start;background:#eef1f0;padding:10px;max-width:80%;overflow-wrap:anywhere;border-radius:6px}
.thread div.mine {align-self:flex-end;background:#d6ece4}
@media(max-width:680px){.campus-tools {justify-content:space-between;gap:2px}.campus-tools uni-button {flex-direction:column;font-size:13px;gap:4px;min-width:44px}}
</style>
