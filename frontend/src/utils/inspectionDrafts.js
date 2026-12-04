// Keep the most recent edit per item until that exact edit has reached the server.
export function createInspectionDrafts(saveItem) {
  const pending = new Map()
  let saving = null

  async function drain() {
    while (pending.size) {
      const [id, draft] = pending.entries().next().value
      await saveItem(id, draft)
      if (pending.get(id) === draft) pending.delete(id)
    }
  }

  return {
    edit(item) {
      pending.set(item.id, {
        score: item.score ?? null,
        defectLevel: item.defectLevel ?? null,
        remark: item.remark ?? null
      })
    },
    hasChanges() {
      return pending.size > 0
    },
    flush() {
      if (!saving) saving = drain().finally(() => { saving = null })
      return saving
    }
  }
}
