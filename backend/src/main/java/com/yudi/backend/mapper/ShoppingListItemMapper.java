package com.yudi.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yudi.backend.entity.ShoppingListItem;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ShoppingListItemMapper extends BaseMapper<ShoppingListItem> {
}
