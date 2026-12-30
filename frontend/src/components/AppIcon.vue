<script setup lang="ts">
import { computed } from 'vue'
import type { IconName } from '@/utils/category'

interface SvgShape {
  tag: 'rect' | 'line' | 'path' | 'polyline' | 'circle' | 'polygon'
  attrs: Record<string, string | number>
}

const props = withDefaults(
  defineProps<{
    name: IconName
    size?: number
    fill?: string
  }>(),
  {
    size: 16,
    fill: 'none',
  },
)

const ICON_SHAPES: Record<IconName, SvgShape[]> = {
  fridge: [
    { tag: 'rect', attrs: { x: 5, y: 2, width: 14, height: 20, rx: 2 } },
    { tag: 'line', attrs: { x1: 5, y1: 10, x2: 19, y2: 10 } },
    { tag: 'line', attrs: { x1: 8, y1: 6, x2: 8, y2: 8 } },
    { tag: 'line', attrs: { x1: 8, y1: 13, x2: 8, y2: 16 } },
  ],
  snow: [
    { tag: 'line', attrs: { x1: 12, y1: 2, x2: 12, y2: 22 } },
    { tag: 'line', attrs: { x1: 2, y1: 12, x2: 22, y2: 12 } },
    { tag: 'line', attrs: { x1: 4.93, y1: 4.93, x2: 19.07, y2: 19.07 } },
    { tag: 'line', attrs: { x1: 19.07, y1: 4.93, x2: 4.93, y2: 19.07 } },
  ],
  box: [
    {
      tag: 'path',
      attrs: {
        d: 'M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z',
      },
    },
    { tag: 'polyline', attrs: { points: '3.27 6.96 12 12.01 20.73 6.96' } },
    { tag: 'line', attrs: { x1: 12, y1: 22.08, x2: 12, y2: 12 } },
  ],
  chef: [
    {
      tag: 'path',
      attrs: {
        d: 'M6 13.87A4 4 0 0 1 7.41 6a5.11 5.11 0 0 1 1.05-1.54 5 5 0 0 1 7.08 0A5.11 5.11 0 0 1 16.59 6 4 4 0 0 1 18 13.87V21H6z',
      },
    },
    { tag: 'line', attrs: { x1: 6, y1: 17, x2: 18, y2: 17 } },
  ],
  receipt: [
    {
      tag: 'path',
      attrs: {
        d: 'M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1z',
      },
    },
    { tag: 'line', attrs: { x1: 8, y1: 7, x2: 16, y2: 7 } },
    { tag: 'line', attrs: { x1: 8, y1: 11, x2: 16, y2: 11 } },
    { tag: 'line', attrs: { x1: 8, y1: 15, x2: 13, y2: 15 } },
  ],
  book: [
    { tag: 'path', attrs: { d: 'M4 19.5A2.5 2.5 0 0 1 6.5 17H20' } },
    { tag: 'path', attrs: { d: 'M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z' } },
  ],
  chart: [
    { tag: 'line', attrs: { x1: 18, y1: 20, x2: 18, y2: 10 } },
    { tag: 'line', attrs: { x1: 12, y1: 20, x2: 12, y2: 4 } },
    { tag: 'line', attrs: { x1: 6, y1: 20, x2: 6, y2: 14 } },
  ],
  sliders: [
    { tag: 'line', attrs: { x1: 4, y1: 21, x2: 4, y2: 14 } },
    { tag: 'line', attrs: { x1: 4, y1: 10, x2: 4, y2: 3 } },
    { tag: 'line', attrs: { x1: 12, y1: 21, x2: 12, y2: 12 } },
    { tag: 'line', attrs: { x1: 12, y1: 8, x2: 12, y2: 3 } },
    { tag: 'line', attrs: { x1: 20, y1: 21, x2: 20, y2: 16 } },
    { tag: 'line', attrs: { x1: 20, y1: 12, x2: 20, y2: 3 } },
    { tag: 'line', attrs: { x1: 1, y1: 14, x2: 7, y2: 14 } },
    { tag: 'line', attrs: { x1: 9, y1: 8, x2: 15, y2: 8 } },
    { tag: 'line', attrs: { x1: 17, y1: 16, x2: 23, y2: 16 } },
  ],
  user: [
    { tag: 'path', attrs: { d: 'M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2' } },
    { tag: 'circle', attrs: { cx: 12, cy: 7, r: 4 } },
  ],
  bell: [
    { tag: 'path', attrs: { d: 'M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9' } },
    { tag: 'path', attrs: { d: 'M13.73 21a2 2 0 0 1-3.46 0' } },
  ],
  plus: [
    { tag: 'line', attrs: { x1: 12, y1: 5, x2: 12, y2: 19 } },
    { tag: 'line', attrs: { x1: 5, y1: 12, x2: 19, y2: 12 } },
  ],
  search: [
    { tag: 'circle', attrs: { cx: 11, cy: 11, r: 8 } },
    { tag: 'line', attrs: { x1: 21, y1: 21, x2: 16.65, y2: 16.65 } },
  ],
  clock: [
    { tag: 'circle', attrs: { cx: 12, cy: 12, r: 10 } },
    { tag: 'polyline', attrs: { points: '12 6 12 12 16 14' } },
  ],
  alert: [
    {
      tag: 'path',
      attrs: {
        d: 'M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z',
      },
    },
    { tag: 'line', attrs: { x1: 12, y1: 9, x2: 12, y2: 13 } },
    { tag: 'line', attrs: { x1: 12, y1: 17, x2: 12.01, y2: 17 } },
  ],
  xcircle: [
    { tag: 'circle', attrs: { cx: 12, cy: 12, r: 10 } },
    { tag: 'line', attrs: { x1: 15, y1: 9, x2: 9, y2: 15 } },
    { tag: 'line', attrs: { x1: 9, y1: 9, x2: 15, y2: 15 } },
  ],
  checkCircle: [
    { tag: 'path', attrs: { d: 'M22 11.08V12a10 10 0 1 1-5.93-9.14' } },
    { tag: 'polyline', attrs: { points: '22 4 12 14.01 9 11.01' } },
  ],
  star: [
    {
      tag: 'polygon',
      attrs: {
        points: '12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2',
      },
    },
  ],
  mic: [
    { tag: 'path', attrs: { d: 'M12 1a3 3 0 0 0-3 3v8a3 3 0 0 0 6 0V4a3 3 0 0 0-3-3z' } },
    { tag: 'path', attrs: { d: 'M19 10v2a7 7 0 0 1-14 0v-2' } },
    { tag: 'line', attrs: { x1: 12, y1: 19, x2: 12, y2: 23 } },
    { tag: 'line', attrs: { x1: 8, y1: 23, x2: 16, y2: 23 } },
  ],
  history: [
    { tag: 'polyline', attrs: { points: '1 4 1 10 7 10' } },
    { tag: 'path', attrs: { d: 'M3.51 15a9 9 0 1 0 2.13-9.36L1 10' } },
  ],
  trash: [
    { tag: 'polyline', attrs: { points: '3 6 5 6 21 6' } },
    {
      tag: 'path',
      attrs: {
        d: 'M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2',
      },
    },
  ],
  edit: [
    {
      tag: 'path',
      attrs: { d: 'M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7' },
    },
    {
      tag: 'path',
      attrs: { d: 'M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z' },
    },
  ],
  close: [
    { tag: 'line', attrs: { x1: 18, y1: 6, x2: 6, y2: 18 } },
    { tag: 'line', attrs: { x1: 6, y1: 6, x2: 18, y2: 18 } },
  ],
  chevLeft: [{ tag: 'polyline', attrs: { points: '15 18 9 12 15 6' } }],
  chevRight: [{ tag: 'polyline', attrs: { points: '9 18 15 12 9 6' } }],
  chevDown: [{ tag: 'polyline', attrs: { points: '6 9 12 15 18 9' } }],
  refresh: [
    { tag: 'polyline', attrs: { points: '23 4 23 10 17 10' } },
    { tag: 'path', attrs: { d: 'M20.49 15a9 9 0 1 1-2.12-9.36L23 10' } },
  ],
  more: [
    { tag: 'circle', attrs: { cx: 12, cy: 12, r: 1 } },
    { tag: 'circle', attrs: { cx: 19, cy: 12, r: 1 } },
    { tag: 'circle', attrs: { cx: 5, cy: 12, r: 1 } },
  ],
  leaf: [
    {
      tag: 'path',
      attrs: {
        d: 'M11 20A7 7 0 0 1 9.8 6.1C15.5 5 17 4.48 19 2c1 2 2 4.18 2 8 0 5.5-4.78 10-10 10z',
      },
    },
    { tag: 'path', attrs: { d: 'M2 21c0-3 1.85-5.36 5.08-6C9.5 14.52 12 13 13 12' } },
  ],
  flame: [
    {
      tag: 'path',
      attrs: {
        d: 'M8.5 14.5A2.5 2.5 0 0 0 11 12c0-1.38-.5-2-1-3-1.072-2.143-.224-4.054 2-6 .5 2.5 2 4.9 4 6.5 2 1.6 3 3.5 3 5.5a7 7 0 1 1-14 0c0-1.153.433-2.294 1-3a2.5 2.5 0 0 0 2.5 2.5z',
      },
    },
  ],
  check: [{ tag: 'polyline', attrs: { points: '20 6 9 17 4 12' } }],
  logout: [
    { tag: 'path', attrs: { d: 'M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4' } },
    { tag: 'polyline', attrs: { points: '16 17 21 12 16 7' } },
    { tag: 'line', attrs: { x1: 21, y1: 12, x2: 9, y2: 12 } },
  ],
}

const shapes = computed(() => ICON_SHAPES[props.name] ?? [])
</script>

<template>
  <svg
    :width="size"
    :height="size"
    viewBox="0 0 24 24"
    :fill="fill"
    stroke="currentColor"
    stroke-width="1.75"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <component :is="shape.tag" v-for="(shape, idx) in shapes" :key="idx" v-bind="shape.attrs" />
  </svg>
</template>
