package com.aiexam.module.kp.service;

import com.aiexam.common.BizException;
import com.aiexam.module.kp.dto.KpTreeNode;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.kp.mapper.KnowledgePointMapper;
import com.aiexam.module.org.service.AuditService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class KnowledgePointService {

    private final KnowledgePointMapper knowledgePointMapper;
    private final AuditService auditService;

    public KnowledgePointService(KnowledgePointMapper knowledgePointMapper, AuditService auditService) {
        this.knowledgePointMapper = knowledgePointMapper;
        this.auditService = auditService;
    }

    /** 获取知识点树（表 6-2：GET /api/knowledge-points/tree）。 */
    public List<KpTreeNode> tree(Long subjectId) {
        LambdaQueryWrapper<KnowledgePoint> qw = new LambdaQueryWrapper<>();
        if (subjectId != null) {
            qw.eq(KnowledgePoint::getSubjectId, subjectId);
        }
        qw.orderByAsc(KnowledgePoint::getLevel, KnowledgePoint::getOrderNo, KnowledgePoint::getId);
        List<KnowledgePoint> all = knowledgePointMapper.selectList(qw);

        Map<Long, KpTreeNode> byId = new LinkedHashMap<>();
        for (KnowledgePoint kp : all) {
            byId.put(kp.getId(), toNode(kp));
        }
        List<KpTreeNode> roots = new ArrayList<>();
        for (KnowledgePoint kp : all) {
            KpTreeNode node = byId.get(kp.getId());
            if (kp.getParentId() == null) {
                roots.add(node);
            } else {
                KpTreeNode parent = byId.get(kp.getParentId());
                if (parent != null) {
                    parent.getChildren().add(node);
                } else {
                    // 父节点被过滤时按根节点处理，避免数据丢失
                    roots.add(node);
                }
            }
        }
        roots.sort(Comparator.comparing(KpTreeNode::getOrderNo, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(KpTreeNode::getId));
        return roots;
    }

    public List<KnowledgePoint> listFlat(Long subjectId) {
        LambdaQueryWrapper<KnowledgePoint> qw = new LambdaQueryWrapper<>();
        if (subjectId != null) {
            qw.eq(KnowledgePoint::getSubjectId, subjectId);
        }
        qw.orderByAsc(KnowledgePoint::getLevel, KnowledgePoint::getOrderNo, KnowledgePoint::getId);
        return knowledgePointMapper.selectList(qw);
    }

    public KnowledgePoint getById(Long id) {
        KnowledgePoint kp = knowledgePointMapper.selectById(id);
        if (kp == null) {
            throw BizException.notFound("知识点不存在");
        }
        return kp;
    }

    /** FR-01-01 知识点体系维护：新增节点。 */
    @Transactional
    public KnowledgePoint create(KnowledgePoint input) {
        validate(input, null);
        input.setId(null);
        knowledgePointMapper.insert(input);
        auditService.record("KP_CREATE", "KNOWLEDGE_POINT", input.getId(),
                Map.of("code", input.getCode(), "name", input.getName()));
        return input;
    }

    /** FR-01-01 知识点体系维护：修改节点。 */
    @Transactional
    public KnowledgePoint update(Long id, KnowledgePoint input) {
        KnowledgePoint existing = getById(id);
        validate(input, id);

        existing.setCode(input.getCode());
        existing.setName(input.getName());
        existing.setSubjectId(input.getSubjectId());
        existing.setOrderNo(input.getOrderNo());
        if (input.getParentId() != null && !Objects.equals(input.getParentId(), existing.getParentId())) {
            // 变更父节点时同步调整层级
            KnowledgePoint parent = getById(input.getParentId());
            existing.setParentId(parent.getId());
            existing.setLevel(parent.getLevel() + 1);
        }
        knowledgePointMapper.updateById(existing);
        auditService.record("KP_UPDATE", "KNOWLEDGE_POINT", id,
                Map.of("code", existing.getCode(), "name", existing.getName()));
        return existing;
    }

    private void validate(KnowledgePoint input, Long excludeId) {
        if (input.getCode() == null || input.getCode().isBlank()) {
            throw new BizException("知识点编码不能为空");
        }
        if (input.getName() == null || input.getName().isBlank()) {
            throw new BizException("知识点名称不能为空");
        }
        if (input.getSubjectId() == null) {
            throw new BizException("学科归属不能为空");
        }
        LambdaQueryWrapper<KnowledgePoint> dup = new LambdaQueryWrapper<KnowledgePoint>()
                .eq(KnowledgePoint::getCode, input.getCode());
        if (excludeId != null) {
            dup.ne(KnowledgePoint::getId, excludeId);
        }
        if (knowledgePointMapper.selectCount(dup) > 0) {
            throw new BizException("知识点编码已存在: " + input.getCode());
        }
        if (input.getParentId() == null) {
            // 一级节点为学科层
            input.setLevel(1);
        } else {
            KnowledgePoint parent = getById(input.getParentId());
            if (parent.getLevel() >= 3) {
                throw new BizException("知识点层级为学科、章节、知识点三级，不能在知识点下再建子节点");
            }
            input.setLevel(parent.getLevel() + 1);
            input.setSubjectId(parent.getSubjectId());
        }
        if (input.getOrderNo() == null) {
            input.setOrderNo(0);
        }
    }

    private KpTreeNode toNode(KnowledgePoint kp) {
        KpTreeNode n = new KpTreeNode();
        n.setId(kp.getId());
        n.setCode(kp.getCode());
        n.setName(kp.getName());
        n.setParentId(kp.getParentId());
        n.setSubjectId(kp.getSubjectId());
        n.setLevel(kp.getLevel());
        n.setOrderNo(kp.getOrderNo());
        return n;
    }

    /** 收集某节点及其全部后代 id（用于按章节回退取题）。 */
    public List<Long> descendantIds(Long kpId) {
        List<KnowledgePoint> all = knowledgePointMapper.selectList(null);
        List<Long> result = new ArrayList<>();
        result.add(kpId);
        boolean added = true;
        while (added) {
            added = false;
            for (KnowledgePoint kp : all) {
                if (kp.getParentId() != null && result.contains(kp.getParentId())
                        && !result.contains(kp.getId())) {
                    result.add(kp.getId());
                    added = true;
                }
            }
        }
        return result;
    }

    /** 找到某知识点的父章节 id。 */
    public Long parentChapterId(Long kpId) {
        KnowledgePoint kp = getById(kpId);
        return kp.getParentId();
    }
}
