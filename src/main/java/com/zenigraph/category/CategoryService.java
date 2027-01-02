package com.zenigraph.category;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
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

    /** 分類が決まっていない支出のカテゴリを返す。名前は変わることがあるため、名前ではなく、専用の列で見分ける。 */
    public Category getUncategorized() {
        return categoryMapper.findUncategorized();
    }

    /**
     * 記録されたすべての店名と、そのカテゴリの対応を返す。多くの店名を一度に調べるときに、店名ごとにSQLを実行しなくて済むよう、まとめて取得する。
     *
     * @return 記録がなければ空
     */
    public Map<String, Category> findAllByShopName() {
        Map<Long, Category> categories =
                categoryMapper.findAll().stream()
                        .collect(Collectors.toMap(Category::id, Function.identity()));
        return categoryMapper.findShopCategories().stream()
                .collect(
                        Collectors.toMap(
                                ShopCategory::shopName,
                                shopCategory -> categories.get(shopCategory.categoryId())));
    }

    /** 店名とカテゴリの組み合わせを記録する。記録済みの店名は上書きする。 */
    public void recordShopCategory(String shopName, long categoryId) {
        categoryMapper.saveShopCategory(shopName, categoryId);
    }
}
