const key = 'aboutlive.demo.v1'
const visitor = { name: '体验同学' }
const samples = [
  [3, '林间', '下课后绕了远路，捡到一场橘子色的日落。', '校园随拍', 'sunset'],
  [2, '小满', '今天的自习搭子，是窗边一整排摇晃的树影。', '自习室', 'library'],
  [1, '远山', '沿着湖边跑完五公里，刚好赶上路灯一盏盏亮起来。', '运动', 'lake']
].map(([id, author, content, topic, cover]) => ({ id, author, content, topic, cover, replies: [] }))

export function demoRequest(path, method, data) {
  if (path === '/me') return visitor
  const posts = JSON.parse(localStorage.getItem(key) || JSON.stringify(samples))
  const url = new URL(path, 'https://example.org')
  const [, , id, action] = url.pathname.split('/')
  if (!id && method === 'GET') {
    const params = url.searchParams
    const scope = params.get('scope')
    const q = params.get('q').trim().toLowerCase()
    return posts.filter(p => (!params.has('before') || p.id < Number(params.get('before')))
      && (scope === 'all' || p[scope])
      && `${p.content} ${p.topic} ${p.author}`.toLowerCase().includes(q))
      .slice(0, 12).map(p => ({ ...p, count: p.replies.length }))
  }
  if (!id) {
    posts.unshift({ ...data, id: Date.now(), author: visitor.name, mine: true, replies: [] })
  } else {
    const post = posts.find(p => p.id === Number(id))
    if (!post) throw Error('动态已删除')
    if (action === 'favorite') post.saved = method === 'PUT'
    else if (action === 'comments') {
      if (method === 'GET') return post.replies
      post.replies.push({ author: visitor.name, content: data.content })
    } else if (method === 'DELETE' && post.mine) posts.splice(posts.indexOf(post), 1)
  }
  try { localStorage.setItem(key, JSON.stringify(posts)) }
  catch { throw Error('浏览器存储空间不足，请清理后重试') }
}
