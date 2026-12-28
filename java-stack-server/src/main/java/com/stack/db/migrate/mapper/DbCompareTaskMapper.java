package com.stack.db.migrate.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.stack.db.migrate.entity.DbCompareTaskEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DbCompareTaskMapper extends BaseMapper<DbCompareTaskEntity> {
}
