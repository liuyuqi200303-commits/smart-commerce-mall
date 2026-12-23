package com.macro.mall.portal.flash;

import com.macro.mall.portal.flash.FlashSaleRecords.Campaign;
import com.macro.mall.portal.flash.FlashSaleRecords.Request;
import com.macro.mall.portal.flash.FlashSaleRecords.Result;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
class FlashSaleRepository {
    private static final RowMapper<Result> RESULT = (rs, row) -> new Result(rs.getString("request_id"),
            rs.getLong("relation_id"), rs.getLong("member_id"), rs.getObject("order_id", Long.class),
            rs.getString("state"), rs.getString("reason"));
    private final JdbcTemplate jdbc;

    Campaign activeCampaign(long relationId) {
        return jdbc.query("""
                SELECT r.product_id, r.flash_promotion_count, r.flash_promotion_price,
                       UNIX_TIMESTAMP(TIMESTAMP(CURRENT_DATE, s.end_time)) * 1000 AS end_at
                FROM sms_flash_promotion_product_relation r
                JOIN sms_flash_promotion p ON p.id = r.flash_promotion_id
                JOIN sms_flash_promotion_session s ON s.id = r.flash_promotion_session_id
                JOIN pms_product product ON product.id = r.product_id
                WHERE r.id = ? AND p.status = 1 AND s.status = 1
                  AND CURRENT_DATE BETWEEN p.start_date AND p.end_date
                  AND CURRENT_TIME >= s.start_time AND CURRENT_TIME < s.end_time
                  AND product.delete_status = 0 AND product.publish_status = 1
                  AND r.flash_promotion_price > 0 AND r.flash_promotion_count > 0
                """, (rs, row) -> new Campaign(rs.getLong(1), rs.getInt(2),
                rs.getBigDecimal(3), rs.getLong(4)), relationId).stream().findFirst().orElse(null);
    }

    int initializeStock(long relationId, int quantity) {
        jdbc.update("INSERT INTO sms_flash_sale_stock (relation_id, remaining) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE relation_id = relation_id", relationId, quantity);
        return jdbc.queryForObject("SELECT remaining FROM sms_flash_sale_stock WHERE relation_id = ?",
                Integer.class, relationId);
    }

    Result lockRequest(Request request) {
        jdbc.update("""
                INSERT INTO sms_flash_sale_request (request_id, relation_id, member_id, state)
                VALUES (?, ?, ?, 'PROCESSING') ON DUPLICATE KEY UPDATE request_id = request_id
                """, request.id(), request.relationId(), request.memberId());
        return jdbc.queryForObject("SELECT * FROM sms_flash_sale_request WHERE request_id = ? FOR UPDATE",
                RESULT, request.id());
    }

    Result find(String requestId, long memberId) {
        return jdbc.query("SELECT * FROM sms_flash_sale_request WHERE request_id = ? AND member_id = ?",
                RESULT, requestId, memberId).stream().findFirst().orElse(null);
    }

    void claimMember(Request request) {
        jdbc.update("UPDATE sms_flash_sale_request SET reserved_member_id = ? WHERE request_id = ?",
                request.memberId(), request.id());
    }

    boolean takeAllocation(long relationId) {
        return jdbc.update("UPDATE sms_flash_sale_stock SET remaining = remaining - 1 "
                + "WHERE relation_id = ? AND remaining > 0", relationId) == 1;
    }

    void reject(String requestId, String reason) {
        jdbc.update("UPDATE sms_flash_sale_request SET state = 'REJECTED', reserved_member_id = NULL, "
                + "reason = ? WHERE request_id = ?", reason, requestId);
    }

    void complete(String requestId, long orderId) {
        jdbc.update("UPDATE sms_flash_sale_request SET state = 'CREATED', order_id = ? WHERE request_id = ?",
                orderId, requestId);
    }

    List<Result> pendingCompensations() {
        return jdbc.query("SELECT * FROM sms_flash_sale_request WHERE redis_sync = 0 "
                + "AND state = 'CANCELLED' ORDER BY request_id LIMIT 50", RESULT);
    }

    void confirmCompensation(String requestId) {
        jdbc.update("UPDATE sms_flash_sale_request SET redis_sync = 1 WHERE request_id = ?", requestId);
    }

    List<Long> expiredOrders() {
        return jdbc.queryForList("""
                SELECT o.id FROM oms_order o
                JOIN oms_order_setting s ON s.id = 1
                WHERE o.order_type = 1 AND o.status = 0 AND o.delete_status = 0
                  AND o.create_time <= DATE_SUB(NOW(), INTERVAL s.normal_order_overtime MINUTE)
                ORDER BY o.create_time LIMIT 50
                """, Long.class);
    }
}
