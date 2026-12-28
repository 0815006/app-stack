package com.stack.db.connection.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.stack.db.connection.entity.DbConnectionConfigEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DbConnectionConfigMapper extends BaseMapper<DbConnectionConfigEntity> {
}
