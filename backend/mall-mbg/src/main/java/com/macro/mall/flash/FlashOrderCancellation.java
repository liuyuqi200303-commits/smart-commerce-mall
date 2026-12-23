package com.macro.mall.flash;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FlashOrderCancellation {
    private final JdbcTemplate jdbc;

    @Transactional
    public boolean close(long orderId) {
        int changed = jdbc.update("""
                UPDATE oms_order SET status = 4
                WHERE id = ? AND order_type = 1 AND status = 0 AND delete_status = 0
                """, orderId);
        if (changed == 0) return false;
        int unlocked = jdbc.update("""
                UPDATE pms_sku_stock sku
                JOIN oms_order_item item ON sku.id = item.product_sku_id
                SET sku.lock_stock = sku.lock_stock - item.product_quantity
                WHERE item.order_id = ? AND sku.lock_stock >= item.product_quantity
                """, orderId);
        int released = jdbc.update("""
                UPDATE sms_flash_sale_stock stock
                JOIN sms_flash_sale_request req ON stock.relation_id = req.relation_id
                SET stock.remaining = stock.remaining + 1,
                    req.state = 'CANCELLED', req.redis_sync = 0
                WHERE req.order_id = ? AND req.state = 'CREATED'
                """, orderId);
        if (unlocked != 1 || released == 0) {
            throw new IllegalStateException("Cannot restore stock for flash sale order " + orderId);
        }
        return true;
    }
}
