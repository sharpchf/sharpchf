<template>
  <div class="pager">
    <el-pagination
      background
      layout="total, sizes, prev, pager, next"
      :page-sizes="[20, 50, 100]"
      :current-page="pager.page"
      :page-size="pager.size"
      :total="pager.total"
      @current-change="onPage"
      @size-change="onSize"
    />
  </div>
</template>

<script setup>
const props = defineProps({ pager: { type: Object, required: true } })
const emit = defineEmits(['change'])

function onPage(page) {
  props.pager.page = page
  emit('change')
}

function onSize(size) {
  props.pager.size = size
  props.pager.page = 1
  emit('change')
}
</script>
