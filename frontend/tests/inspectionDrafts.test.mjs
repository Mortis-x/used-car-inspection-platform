import test from 'node:test'
import assert from 'node:assert/strict'
import { createInspectionDrafts } from '../src/utils/inspectionDrafts.js'

test('keeps edits on the original item when switching and clearing a field', async () => {
  const saved = []
  const drafts = createInspectionDrafts(async (id, data) => saved.push([id, data.score]))
  const item = { id: 12, score: 91 }
  drafts.edit(item)
  drafts.edit({ id: 13, score: undefined })
  item.score = 0
  await drafts.flush()
  assert.deepEqual(saved, [[12, 91], [13, null]])
})

test('submission waits for an edit made during an earlier save', async () => {
  let release
  const saved = []
  const drafts = createInspectionDrafts(async (id, data) => {
    if (!saved.length) await new Promise(resolve => { release = resolve })
    saved.push(data.score)
  })
  drafts.edit({ id: 1, score: 70 })
  const first = drafts.flush()
  drafts.edit({ id: 1, score: 80 })
  const submit = drafts.flush()
  release()
  await Promise.all([first, submit])
  assert.deepEqual(saved, [70, 80])
  assert.equal(drafts.hasChanges(), false)
})

test('a failed draft remains available for retry', async () => {
  let fail = true
  const drafts = createInspectionDrafts(async () => {
    if (fail) throw new Error('offline')
  })
  drafts.edit({ id: 1, remark: '检查发动机' })
  await assert.rejects(drafts.flush(), /offline/)
  assert.equal(drafts.hasChanges(), true)
  fail = false
  await drafts.flush()
  assert.equal(drafts.hasChanges(), false)
})
