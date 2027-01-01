package com.zenigraph.category;

import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CategoryMapper {

    List<Category> findAll();

    Optional<Category> findById(long id);

    void saveShopCategory(String shopName, long categoryId);
}
