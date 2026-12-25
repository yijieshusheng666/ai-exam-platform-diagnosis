package com.aiexam.module.kp.dto;

import java.util.ArrayList;
import java.util.List;

/** 知识点树节点。 */
public class KpTreeNode {

    private Long id;
    private String code;
    private String name;
    private Long parentId;
    private Long subjectId;
    private Integer level;
    private Integer orderNo;
    private List<KpTreeNode> children = new ArrayList<>();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public Long getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Long subjectId) {
        this.subjectId = subjectId;
    }

    public Integer getLevel() {
        return level;
    }

    public void setLevel(Integer level) {
        this.level = level;
    }

    public Integer getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(Integer orderNo) {
        this.orderNo = orderNo;
    }

    public List<KpTreeNode> getChildren() {
        return children;
    }

    public void setChildren(List<KpTreeNode> children) {
        this.children = children;
    }
}
