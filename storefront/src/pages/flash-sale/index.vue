<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import { fetchAddressListAPI } from '@/apis/address'
import { getProductDetailAPI } from '@/apis/product'
import { http } from '@/utils/http'
import type { MemberReceiveAddress } from '@/types/address'
import type { PmsPortalProductDetail, PmsSkuStock } from '@/types/product'

type OrderStatus = { status: 'PENDING' | 'CREATED' | 'REJECTED' | 'CANCELLED'; orderId?: number; reason?: string }

const relationId = ref(0)
const productId = ref(0)
const price = ref('')
const product = ref<PmsPortalProductDetail>()
const addresses = ref<MemberReceiveAddress[]>([])
const selectedSku = ref(0)
const selectedAddress = ref(0)
const requestId = ref('')
const status = ref<OrderStatus>()
const submitting = ref(false)
const error = ref('')
const skuList = computed(() => product.value?.skuStockList ?? [])
const canSubmit = computed(() => !!skuList.value[selectedSku.value] && !!addresses.value[selectedAddress.value])
let timer: ReturnType<typeof setTimeout> | undefined
let disposed = false

onLoad((options) => {
  relationId.value = Number(options?.relationId)
  productId.value = Number(options?.productId)
  price.value = options?.price ?? ''
})

onShow(async () => {
  if (!Number.isSafeInteger(relationId.value) || relationId.value <= 0
    || !Number.isSafeInteger(productId.value) || productId.value <= 0) {
    error.value = '秒杀商品不存在'
    return
  }
  if (!uni.getStorageSync('token')) return
  try {
    const [detail, addressList] = await Promise.all([
      getProductDetailAPI(productId.value),
      fetchAddressListAPI(),
    ])
    product.value = detail.data
    addresses.value = addressList.data
    selectedAddress.value = Math.max(0, addresses.value.findIndex((address) => address.defaultStatus === 1))
  } catch {
    error.value = '商品或地址加载失败，请返回后重试'
  }
})

onUnload(() => {
  disposed = true
  clearTimeout(timer)
})

function skuLabel(sku: PmsSkuStock) {
  try {
    const attributes = JSON.parse(sku.spData || '[]') as Array<{ key: string; value: string }>
    return attributes.map(({ key, value }) => key + '：' + value).join(' / ') || sku.skuCode
  } catch {
    return sku.skuCode
  }
}

async function submit() {
  if (!uni.getStorageSync('token')) {
    uni.navigateTo({ url: '/pages/public/login' })
    return
  }
  if (!canSubmit.value || submitting.value || requestId.value) return
  submitting.value = true
  error.value = ''
  try {
    const { data } = await http<{ requestId: string }>({
      url: '/flash-sale/orders',
      method: 'POST',
      data: {
        relationId: relationId.value,
        skuId: skuList.value[selectedSku.value].id,
        addressId: addresses.value[selectedAddress.value].id,
      },
    })
    requestId.value = data.requestId
    await refreshStatus()
  } catch {
    error.value = '抢购请求未完成，请重试'
  } finally {
    submitting.value = false
  }
}

async function refreshStatus() {
  if (!requestId.value || disposed) return
  clearTimeout(timer)
  try {
    const { data } = await http<OrderStatus>({
      url: '/flash-sale/orders/' + requestId.value,
      method: 'GET',
    })
    status.value = data
    error.value = ''
    if (data.status === 'PENDING' && !disposed) timer = setTimeout(refreshStatus, 2000)
  } catch {
    error.value = '查询失败，可以刷新抢购结果'
  }
}

function viewOrder() {
  if (status.value?.orderId) {
    uni.redirectTo({ url: '/pages/order/orderDetail?orderId=' + status.value.orderId })
  }
}

const reasons: Record<string, string> = {
  REQUEST_EXPIRED: '处理超时，请在活动有效时重试',
  INVALID_ADDRESS_OR_MEMBER: '收货地址或会员状态无效',
  PRODUCT_UNAVAILABLE: '商品或规格不可购买',
  SKU_SOLD_OUT: '所选规格已售罄',
  ACTIVITY_SOLD_OUT: '活动库存已售罄',
  ALREADY_ORDERED: '该活动商品每人限购一次',
}
</script>

<template>
  <view class="flash-page">
    <view class="section">
      <text class="title">{{ product?.product.name || '限时秒杀' }}</text>
      <text v-if="price" class="price">¥{{ price }}</text>
    </view>
    <template v-if="!requestId">
      <picker
        v-if="skuList.length"
        class="section"
        :range="skuList.map(skuLabel)"
        :value="selectedSku"
        @change="selectedSku = Number($event.detail.value)"
      >
        <text>商品规格：{{ skuLabel(skuList[selectedSku]) }} ›</text>
      </picker>
      <picker
        v-if="addresses.length"
        class="section"
        :range="addresses.map(({ name, detailAddress }) => name + ' ' + detailAddress)"
        :value="selectedAddress"
        @change="selectedAddress = Number($event.detail.value)"
      >
        <text>收货地址：{{ addresses[selectedAddress].detailAddress }} ›</text>
      </picker>
      <navigator v-else-if="product" class="section" url="/pages/address/address">
        添加收货地址 ›
      </navigator>
      <button class="action" :loading="submitting" :disabled="submitting" @click="submit">立即抢购</button>
    </template>
    <view v-else class="section">
      <text v-if="status?.status === 'REJECTED'">{{ reasons[status.reason || ''] || '抢购未成功' }}</text>
      <text v-else-if="status?.status === 'CANCELLED'">订单已关闭</text>
      <button v-else-if="status?.status === 'CREATED'" class="action" @click="viewOrder">查看待支付订单</button>
      <text v-else>正在生成订单</text>
      <button v-if="error" size="mini" @click="refreshStatus">刷新结果</button>
      <button v-if="status?.status === 'REJECTED' && status.reason !== 'ALREADY_ORDERED'"
        size="mini" @click="requestId = ''; status = undefined">重新抢购</button>
    </view>
    <text v-if="error" class="error">{{ error }}</text>
  </view>
</template>

<style scoped>
.flash-page { min-height: 100vh; background: #f6f6f7; padding: 28rpx; }
.section { display: block; padding: 24rpx; margin-bottom: 16rpx; background: #fff; border-radius: 16rpx; }
.title { display: block; font-size: 34rpx; font-weight: 600; }
.price { display: block; color: #b32644; margin-top: 12rpx; }
.action { background: #b32644; color: #fff; }
.error { display: block; color: #96213b; margin-top: 20rpx; }
</style>
