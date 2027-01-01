package com.zenigraph.category;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** カテゴリの検索と、店名とカテゴリの組み合わせの記録。ほかのパッケージは、このクラスを通してカテゴリを使う。 */
@Service
public class CategoryService {

    private final CategoryMapper categoryMapper;

    public CategoryService(CategoryMapper categoryMapper) {
        this.categoryMapper = categoryMapper;
    }

    /** すべてのカテゴリを、区分ごとに表示順で返す。 */
    public Map<EntryType, List<Category>> findAllByType() {
        return categoryMapper.findAll().stream()
                .collect(
                        Collectors.groupingBy(
                                Category::entryType,
                                () -> new EnumMap<>(EntryType.class),
                                Collectors.toList()));
    }

    /**
     * カテゴリを1件探す。
     *
     * @return 存在しなければ空
     */
    public Optional<Category> find(long id) {
        return categoryMapper.findById(id);
    }

    /** カテゴリが存在するかを調べる。 */
    public boolean exists(long id) {
        return find(id).isPresent();
    }

    /** 店名とカテゴリの組み合わせを記録する。記録済みの店名は上書きする。 */
    public void recordShopCategory(String shopName, long categoryId) {
        categoryMapper.saveShopCategory(shopName, categoryId);
    }
}
