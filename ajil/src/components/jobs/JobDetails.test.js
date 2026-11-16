import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createRequire } from 'node:module'
import { build } from 'esbuild'

const built = await build({
  stdin: { contents: `import React from 'react'; import { renderToStaticMarkup } from 'react-dom/server'; import JobDetails from './JobDetails.jsx'; export const render = props => renderToStaticMarkup(React.createElement(JobDetails, props));`, resolveDir: fileURLToPath(new URL('.', import.meta.url)), loader: 'jsx' },
  bundle: true, platform: 'node', format: 'cjs', jsx: 'automatic', write: false,
  define: { 'import.meta.env.DEV': 'false' },
})
const compiled = { exports: {} }
new Function('require', 'module', 'exports', built.outputFiles[0].text)(createRequire(import.meta.url), compiled, compiled.exports)
const { render } = compiled.exports
const task = { id: 7, code: 'JOB-HIDDEN-CODE', desc: 'Ажлын гол тайлбар', assignedTo: 2, assignedToName: 'Ажилтан Бат', status: 'new', createdByName: 'CREATOR_EXTRA', due: '2026-11-12' }
const actions = { onLoadExtras: async () => ({}), onAssign() {}, onUpload() {}, onCancel() {}, onConfirm() {}, onAccept() {}, onStatusChange() {} }

test('a public job lets other members comment and upload without taking over the responsible employee actions', () => {
  const html = render({ t: { ...task, isPublic: true }, me: { id: 3, role: 'moderator' }, ...actions, onComment() {} })
  assert.match(html, /Бүх нийтийн ажил/)
  assert.match(html, /Сэтгэгдэл бичих/)
  assert.match(html, /Файл нэмэх/)
  assert.doesNotMatch(html, /Ажил хүлээн авах|Ажил дууссаныг зөвшөөрөх|Хариуцагч өөрчлөх/)
  const privateHtml = render({ t: task, me: { id: 3, role: 'moderator' }, ...actions, onComment() {} })
  assert.doesNotMatch(privateHtml, /Сэтгэгдэл бичих|Файл нэмэх/)
})

test('job details keep essential information visible and place secondary information in closed disclosures', () => {
  const html = render({ t: task, me: { id: 1, role: 'director' }, ...actions })
  const visible = html.replace(/<details\b[^>]*>[\s\S]*?<\/details>/g, '')
  assert.match(visible, /Ажлын гол тайлбар/)
  assert.match(visible, /Ажилтан Бат/)
  assert.match(visible, /Дуусгах хугацаа/)
  assert.doesNotMatch(visible, /JOB-HIDDEN-CODE|CREATOR_EXTRA|Ажил цуцлах|Хариуцах гишүүн|Хавсаргах/)
  assert.match(html, /<summary[^>]*>Нэмэлт мэдээлэл<\/summary>/)
  assert.match(html, /<summary[^>]*>Үйлдлийн түүх/)
  assert.doesNotMatch(html, /<details[^>]*\sopen(?:=|\s|>)/)
  assert.doesNotMatch(html, /Ажил дууссаныг зөвшөөрөх/)
})

test('unassigned work exposes assignment while cancelled work exposes no mutation controls', () => {
  const unassigned = render({ t: { ...task, assignedTo: null, assignedToName: '' }, me: { id: 1, role: 'director' }, ...actions })
  assert.match(unassigned, /<details[^>]*\sopen=""[^>]*><summary[^>]*>Хариуцсан ажилтан томилох/)
  const cancelled = render({ t: { ...task, status: 'cancelled' }, me: { id: 2, role: 'director' }, ...actions })
  assert.match(cancelled, /Энэ ажил цуцлагдсан/)
  assert.doesNotMatch(cancelled, /Файл нэмэх|Хариуцах гишүүн|Ажил цуцлах|Ажил хүлээн авах|Ажил дууссаныг зөвшөөрөх/)
})
