import { demoRequest } from './demo'

export const demo = import.meta.env.MODE === 'demo'

export async function request(path, method = 'GET', data) {
  if (demo) return demoRequest(path, method, data)
  const response = await fetch('/api' + path, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  })
  if (!response.ok) {
    const message = {
      400: '请检查内容长度和格式', 401: path === '/login' ? '昵称或密码有误' : '请先登录',
      403: '没有管理权限', 404: '记录不存在，请刷新', 409: '这个昵称已被使用'
    }[response.status]
    const error = new Error(message || '暂时无法访问服务')
    error.status = response.status
    throw error
  }
  const text = await response.text()
  return text ? JSON.parse(text) : null
}

export async function compress(file) {
  if (!file.type.startsWith('image/') || file.size > 12 * 1024 * 1024) throw Error('请选择 12 MB 以内的图片')
  const bitmap = await createImageBitmap(file)
  const canvas = document.createElement('canvas')
  const scale = Math.min(1, 1200 / Math.max(bitmap.width, bitmap.height))
  canvas.width = bitmap.width * scale
  canvas.height = bitmap.height * scale
  canvas.getContext('2d').drawImage(bitmap, 0, 0, canvas.width, canvas.height)
  bitmap.close()
  const jpeg = canvas.toDataURL('image/jpeg', 0.78)
  if (jpeg.length > 700000) throw Error('图片过大，请裁剪后再试')
  return jpeg
}
