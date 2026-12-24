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

type Proposal = {
  token: string
  quote: {
    name: string
    specs?: string
    skuId: number
    quantity: number
    subtotal: number
    promotion: number
    discount: number
    payable: number
    coupon?: string
  }
  state?: 'sending' | 'done' | 'cancelled' | 'failed'
}
type Reply = { answer: string; products: Product[]; proposals?: Proposal[] }
type Turn = { message: string; reply: string; products: Product[]; proposals?: Proposal[] }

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
  try {
    const { data } = await http<Reply>({
      url: '/shopping-agent/chat',
      method: 'POST',
      timeout: 90000,
      data: { message: question },
    })
    if (generation !== accountGeneration) return
    turns.value.push({ message: question, reply: data.answer, products: data.products, proposals: data.proposals })
    if (message.value.trim() === question) message.value = ''
  } catch {
    // The shared request handler shows the error. Keep the question for retry.
  } finally {
    sending.value = false
  }
}

function specifications(raw?: string) {
  if (!raw) return ''
  try {
    return JSON.parse(raw).map((pair: { value: string }) => pair.value).join(' / ')
  } catch {
    return raw
  }
}

async function confirmCart(proposal: Proposal) {
  if (proposal.state || accountToken !== uni.getStorageSync('token')) return
  proposal.state = 'sending'
  try {
    const { data } = await http<boolean>({
      url: '/shopping-agent/cart/confirm/' + proposal.token,
      method: 'POST',
    })
    proposal.state = data === true ? 'done' : 'failed'
  } catch {
    proposal.state = 'failed'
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
      <view v-for="proposal in turn.proposals" :key="proposal.token" class="proposal">
        <text>{{ proposal.quote.name }} × {{ proposal.quote.quantity }}</text>
        <text>规格 {{ specifications(proposal.quote.specs) || proposal.quote.skuId }}</text>
        <text>小计 ¥{{ proposal.quote.subtotal }} · 促销减 ¥{{ proposal.quote.promotion }}</text>
        <text v-if="proposal.quote.discount">{{ proposal.quote.coupon }} 减 ¥{{ proposal.quote.discount }}</text>
        <text class="price">单独结算预估 ¥{{ proposal.quote.payable }}，不含运费及积分</text>
        <template v-if="!proposal.state">
          <text>请在 5 分钟内确认，实际金额以结算页为准</text>
          <view>
            <button size="mini" @click="proposal.state = 'cancelled'">取消</button>
            <button size="mini" type="primary" @click="confirmCart(proposal)">确认加入购物车</button>
          </view>
        </template>
        <text v-else-if="proposal.state === 'done'">已加入购物车</text>
        <text v-else-if="proposal.state === 'cancelled'">已取消</text>
        <text v-else-if="proposal.state === 'failed'">未确认成功，请检查购物车后重新询价</text>
        <text v-else>正在确认…</text>
      </view>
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
.proposal {
  display: flex;
  flex-direction: column;
  gap: 14rpx;
  margin: 20rpx 0;
  padding: 24rpx;
  background: #fff;
  border-radius: 18rpx;
  font-size: 26rpx;
}
.proposal button { margin-right: 12rpx; }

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
