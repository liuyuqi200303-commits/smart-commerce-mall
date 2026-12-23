-- Apply once to the same schema used by mall-portal, after mall.sql.
CREATE TABLE IF NOT EXISTS sms_flash_sale_stock (
    relation_id BIGINT NOT NULL PRIMARY KEY,
    remaining INT NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS sms_flash_sale_request (
    request_id CHAR(36) NOT NULL PRIMARY KEY,
    relation_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    reserved_member_id BIGINT NULL,
    order_id BIGINT NULL,
    state VARCHAR(16) NOT NULL,
    reason VARCHAR(48) NULL,
    redis_sync TINYINT NOT NULL DEFAULT 1,
    UNIQUE KEY uq_flash_sale_member (relation_id, reserved_member_id),
    UNIQUE KEY uq_flash_sale_order (order_id),
    KEY idx_flash_sale_sync (redis_sync, state)
) ENGINE=InnoDB;
