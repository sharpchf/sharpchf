import { reactive, watch } from 'vue'

export const PAGE_SIZES = [20, 50, 100]

export function useLocalPager(source) {
  const pager = reactive({
    page: 1,
    size: 20,
    total: 0,
    rows: []
  })
  const sync = () => {
    const list = source.value || []
    pager.total = list.length
    const maxPage = Math.max(1, Math.ceil(pager.total / pager.size) || 1)
    if (pager.page > maxPage) pager.page = maxPage
    const start = (pager.page - 1) * pager.size
    pager.rows = list.slice(start, start + pager.size)
  }
  watch([source, () => pager.page, () => pager.size], sync, { immediate: true, deep: true })
  return pager
}

export function useServerPager(fetchPage) {
  const pager = reactive({
    page: 1,
    size: 20,
    total: 0,
    rows: [],
    async load() {
      const data = await fetchPage(pager.page, pager.size)
      pager.rows = data.list || []
      pager.total = Number(data.total || 0)
      const maxPage = Math.max(1, Math.ceil(pager.total / pager.size) || 1)
      if (pager.page > maxPage) {
        pager.page = maxPage
        return pager.load()
      }
    },
    async reset() {
      pager.page = 1
      await pager.load()
    }
  })
  return pager
}
