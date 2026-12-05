CREATE TEMPORARY TABLE sold_vehicle_open_intention (id BIGINT PRIMARY KEY) ENGINE = InnoDB;

START TRANSACTION;
INSERT INTO sold_vehicle_open_intention (id)
SELECT i.id
FROM intention_order i
JOIN inspection_report r ON r.id = i.report_id
WHERE i.status IN ('PENDING', 'COUNTERED')
  AND EXISTS (
      SELECT 1 FROM intention_order sold
      JOIN inspection_report prior ON prior.id = sold.report_id
      WHERE prior.vehicle_id = r.vehicle_id AND sold.status = 'ACCEPTED'
  );

INSERT INTO audit_log (username, action, biz_type, biz_id, detail)
SELECT 'SYSTEM', 'UPDATE', 'INTENTION', i.id,
       CONCAT('车辆已有成交记录，系统关闭旧意向。原状态：', i.status)
FROM intention_order i JOIN sold_vehicle_open_intention pending ON pending.id = i.id;

UPDATE intention_order i JOIN sold_vehicle_open_intention pending ON pending.id = i.id
SET i.status = 'CANCELLED';
COMMIT;

DROP TEMPORARY TABLE sold_vehicle_open_intention;
