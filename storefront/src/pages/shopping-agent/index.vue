<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { http } from '@/utils/http'

type Product = {
  id: number | string
  name: string
  brandName?: string
  price: number
  imageUrl?: string
}

type Reply = { answer: string; products: Product[] }
type Turn = { message: string; reply: string; products: Product[] }

const message = ref('')
const turns = ref<Turn[]>([])
const sending = ref(false)
let accountToken = ''
let accountGeneration = 0

onShow(() => {
  const token = String(uni.getStorageSync('token') || '')
  if (token !== accountToken) {
    accountToken = token
    accountGeneration += 1
    turns.value = []
    message.value = ''
  }
})

async function send() {
  const question = message.value.trim()
  if (!question || sending.value) return
  if (!uni.getStorageSync('token')) {
    uni.navigateTo({ url: '/pages/public/login' })
    return
  }

  const generation = accountGeneration
  sending.value = true
  const history = turns.value.slice(-6).map(({ message, reply }) => ({
    message,
    reply: reply.slice(0, 2000),
  }))

  try {
    const { data } = await http<Reply>({
      url: '/shopping-agent/chat',
      method: 'POST',
      timeout: 90000,
      data: { message: question, history },
    })
    if (generation !== accountGeneration) return
    turns.value.push({ message: question, reply: data.answer, products: data.products })
    if (message.value.trim() === question) message.value = ''
  } catch {
    // The shared request handler shows the error. Keep the question for retry.
  } finally {
    sending.value = false
  }
}

function openProduct(id: Product['id']) {
  uni.navigateTo({ url: `/pages/product/product?id=${encodeURIComponent(id)}` })
}
</script>

<template>
  <view class="shopping-agent">
    <view v-if="turns.length === 0" class="intro">
      <text>告诉我想买什么、预算多少，我会从商城帮你找。</text>
    </view>
    <view v-for="(turn, index) in turns" :key="index" class="turn">
      <text class="question">{{ turn.message }}</text>
      <text class="answer">{{ turn.reply }}</text>
      <view
        v-for="product in turn.products"
        :key="product.id"
        class="product"
        @click="openProduct(product.id)"
      >
        <image v-if="product.imageUrl" class="picture" :src="product.imageUrl" mode="aspectFit" />
        <view class="product-text">
          <text>{{ product.name }}</text>
          <text v-if="product.brandName" class="brand">{{ product.brandName }}</text>
          <text class="price">¥{{ product.price }}</text>
        </view>
        <text class="brand">查看详情 ›</text>
      </view>
    </view>
    <form class="composer" @submit="send">
      <input
        v-model="message"
        class="input"
        :maxlength="500"
        confirm-type="send"
        placeholder="例如：300 元以内的蓝牙耳机"
        @confirm="send"
      />
      <button
        class="send"
        form-type="submit"
        :disabled="sending || !message.trim()"
        :loading="sending"
      >
        发送
      </button>
    </form>
  </view>
</template>

<style scoped>
.shopping-agent { min-height: 100vh; padding: 28rpx; background: #f6f6f7; }
.intro, .answer, .question, .product, .composer { border-radius: 16rpx; padding: 22rpx; }
.intro, .answer, .product, .composer { background: #fff; }
.intro, .turn { margin-bottom: 22rpx; }
.question { display: block; margin: 0 0 14rpx 44rpx; background: #ffe9ec; }
.answer { display: block; white-space: pre-wrap; line-height: 1.6; overflow-wrap: anywhere; }
.product { display: flex; align-items: center; gap: 14rpx; margin-top: 12rpx; }
.picture { width: 94rpx; height: 94rpx; flex-shrink: 0; }
.product-text { display: grid; flex: 1; gap: 6rpx; }
.brand { color: #67676e; font-size: 24rpx; }
.price { color: #b32644; }
.composer { display: flex; align-items: center; gap: 12rpx; }
.input { flex: 1; min-width: 0; font-size: 28rpx; }
.send { margin: 0; padding: 0 20rpx; line-height: 64rpx; font-size: 26rpx; color: white; background: #b32644; }
</style>
