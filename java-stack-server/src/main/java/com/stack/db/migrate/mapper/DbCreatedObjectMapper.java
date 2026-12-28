package com.stack.db.migrate.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.stack.db.migrate.entity.DbCreatedObjectEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DbCreatedObjectMapper extends BaseMapper<DbCreatedObjectEntity> {
}
