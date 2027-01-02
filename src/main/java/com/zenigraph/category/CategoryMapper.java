package com.zenigraph.category;

import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

/** カテゴリと、店名とカテゴリの記録を読み書きするSQL。 */
@Mapper
public interface CategoryMapper {

    /** 支出と収入のカテゴリを、合わせて表示順で返す。 */
    List<Category> findAll();

    /**
     * カテゴリを1件探す。
     *
     * @return 存在しなければ空
     */
    Optional<Category> findById(long id);

    /** CSVの明細に、店名とカテゴリの記録がないときに割り当てるカテゴリを返す。 */
    Category findUncategorized();

    /**
     * 店名とカテゴリの記録をすべて返す。
     *
     * @return なければ空の一覧
     */
    List<ShopCategory> findShopCategories();

    /** 店名に対応するカテゴリを保存する。保存済みの店名は、最後に選ばれたカテゴリを使うため、上書きする。 */
    void saveShopCategory(String shopName, long categoryId);
}
