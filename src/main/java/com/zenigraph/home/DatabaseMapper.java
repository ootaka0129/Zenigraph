package com.zenigraph.home;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface DatabaseMapper {

    String findVersion();
}
