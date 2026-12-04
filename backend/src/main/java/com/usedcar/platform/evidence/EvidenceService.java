package com.usedcar.platform.evidence;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.usedcar.platform.evidence.dto.ChainNode;
import com.usedcar.platform.evidence.dto.ChainVerification;
import com.usedcar.platform.report.InspectionReport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
public class EvidenceService {

    private final EvidenceChainMapper chainMapper;
    private final ChainHeadMapper headMapper;

    public EvidenceService(EvidenceChainMapper chainMapper,
                           ChainHeadMapper headMapper) {
        this.chainMapper = chainMapper;
        this.headMapper = headMapper;
    }

    /**
     * 追加一条存证记录。必须在事务内调用：chain_head 行锁会一直持有到事务提交，
     * 从而保证并发情况下序号连续、前序哈希不断裂。
     */
    @Transactional
    public EvidenceChainRecord append(InspectionReport report, String reportHash, Instant issuedAt) {
        ChainHead head = headMapper.selectForUpdate();
        long seq = head.getSeqNo() + 1;
        String recordHash = HashChain.recordHash(head.getLastHash(), reportHash, issuedAt);

        EvidenceChainRecord record = new EvidenceChainRecord();
        record.setReportId(report.getId());
        record.setReportNo(report.getReportNo());
        record.setSeqNo(seq);
        record.setPrevHash(head.getLastHash());
        record.setReportHash(reportHash);
        record.setRecordHash(recordHash);
        record.setIssuedAt(LocalDateTime.ofInstant(issuedAt, ZoneId.systemDefault()));
        chainMapper.insert(record);

        head.setSeqNo(seq);
        head.setLastHash(recordHash);
        headMapper.updateById(head);
        return record;
    }

    public List<EvidenceChainRecord> list() {
        return chainMapper.selectList(Wrappers.<EvidenceChainRecord>lambdaQuery()
                .orderByAsc(EvidenceChainRecord::getSeqNo));
    }

    public ChainHead head() {
        return headMapper.selectById(1);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ChainVerification verifyAll() {
        List<ChainNode> nodes = new ArrayList<>();
        for (EvidenceChainRecord record : list()) {
            nodes.add(new ChainNode(
                    record.getSeqNo(),
                    record.getPrevHash(),
                    record.getReportHash(),
                    record.getRecordHash(),
                    toInstant(record.getIssuedAt())));
        }
        ChainVerification verification = HashChain.verify(nodes);
        if (!verification.valid()) {
            return verification;
        }
        ChainNode last = nodes.get(nodes.size() - 1);
        ChainHead head = head();
        if (head == null || !Long.valueOf(last.seqNo()).equals(head.getSeqNo())
                || !last.recordHash().equals(head.getLastHash())) {
            return ChainVerification.fail(last.seqNo(), "末条存证记录与链头不一致");
        }
        return verification;
    }

    private Instant toInstant(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).toInstant();
    }
}
