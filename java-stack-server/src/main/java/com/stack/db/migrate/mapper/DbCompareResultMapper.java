package com.stack.db.migrate.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.stack.db.migrate.entity.DbCompareResultEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DbCompareResultMapper extends BaseMapper<DbCompareResultEntity> {
}
