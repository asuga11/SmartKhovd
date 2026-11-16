import test from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { createContext, SourceTextModule, SyntheticModule } from 'node:vm'
const source = await readFile(new URL('./useAsyncAction.js', import.meta.url), 'utf8')
async function setup() {
  const updates = [], cleanup = []
  const context = createContext({})
  const react = { useRef: value => ({current:value}), useCallback: fn => fn, useEffect: fn => cleanup.push(fn()), useState: value => [value, next => updates.push(next)] }
  const module = new SourceTextModule(source, {context})
  await module.link(() => new SyntheticModule(Object.keys(react), function(){ for (const [key,value] of Object.entries(react)) this.setExport(key,value) }, {context}))
  await module.evaluate()
  return { action:module.namespace.default(), updates, unmount:()=>cleanup.forEach(fn=>fn?.()) }
}
test('pending actions ignore repeated clicks and unlock after completion', async () => {
  const {action} = await setup()
  let finish, calls = 0
  const first = action.run(() => { calls++; return new Promise(resolve => {finish=resolve}) })
  assert.equal(await action.run(() => {calls++;}), null)
  assert.equal(calls,1)
  finish(true)
  assert.equal(await first,true)
  assert.equal(await action.run(async()=>42),42)
})
test('failed action exposes an error and permits retry', async () => {
  const {action,updates} = await setup()
  assert.equal(await action.run(async()=>{throw new Error('Connection failed')}),false)
  assert.ok(updates.includes('Connection failed'))
  assert.equal(await action.run(async()=>true),true)
})
test('unmounted screens do not receive late action state updates', async () => {
  const {action,updates,unmount} = await setup()
  let finish
  const pending = action.run(()=>new Promise(resolve=>{finish=resolve}))
  unmount(); updates.length=0
  finish(true); await pending
  assert.equal(updates.length,0)
})
