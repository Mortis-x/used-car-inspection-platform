-- 答辩演示用 SQL
-- 用法：在 DataGrip / IDEA Database / mysql 命令行执行

-- ============================================
-- ① 还原：把里程改回报告存证的值（验真变绿）
-- 演示前先执行这一句，确保报告 RP20261203691345 是绿色的
-- ============================================
UPDATE vehicle SET mileage = 92000 WHERE id = 2;

-- ============================================
-- ② 制造篡改：把里程改成 42000（验真变红）
-- 在评委面前执行这一句，然后刷新验真页
-- ============================================
-- UPDATE vehicle SET mileage = 42000 WHERE id = 2;

-- ============================================
-- ③ 查看存证表，答辩时指着讲
-- ============================================
-- SELECT seq_no, prev_hash, LEFT(report_hash, 16) AS report_hash, LEFT(record_hash, 16) AS record_hash
-- FROM evidence_chain ORDER BY seq_no;

-- ============================================
-- ④ 演示用报告清单（哪些是绿的、哪些是红的）
-- ============================================
-- SELECT r.report_no, r.version, r.total_score, r.grade, r.status, v.plate_no, v.mileage
-- FROM inspection_report r JOIN vehicle v ON v.id = r.vehicle_id
-- ORDER BY r.id;
