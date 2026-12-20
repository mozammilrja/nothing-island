package dev.island.fitness.catalog

import dev.island.data.FoodItemEntity

/**
 * Curated offline food reference database covering everyday Indian & international foods
 * using standard public USDA FoodData Central / IFCT-aligned values per serving.
 */
object FoodCatalog {
    val seedFoods: List<FoodItemEntity> = listOf(
        // Indian staples & dishes
        food("roti_wheat", "Whole Wheat Roti (Chapati)", "Grains", "1 medium (35 g)", 35f, 104, 3.3f, 20.5f, 0.9f, 2.7f, 0.4f, 120f, 95f, 10f, 1.1f, true),
        food("phulka_ghee", "Ghee Phulka", "Grains", "1 medium (38 g)", 38f, 130, 3.3f, 20.5f, 3.9f, 2.7f, 0.4f, 120f, 95f, 10f, 1.1f, true),
        food("steamed_rice", "Steamed White Rice", "Grains", "1 katori (150 g)", 150f, 195, 4.0f, 42.3f, 0.4f, 0.6f, 0.1f, 3f, 52f, 15f, 0.3f, true),
        food("brown_rice", "Cooked Brown Rice", "Grains", "1 katori (150 g)", 150f, 168, 3.8f, 35.0f, 1.3f, 2.7f, 0.5f, 7f, 118f, 15f, 0.8f, true),
        food("dal_tadka", "Dal Tadka (Toor Dal)", "Lentils", "1 katori (180 g)", 180f, 198, 9.2f, 25.0f, 6.8f, 5.4f, 1.4f, 420f, 340f, 32f, 2.2f, true),
        food("moong_dal", "Yellow Moong Dal Soup", "Lentils", "1 katori (180 g)", 180f, 154, 10.1f, 22.8f, 2.4f, 4.9f, 1.1f, 340f, 310f, 28f, 1.9f, true),
        food("rajma_curry", "Rajma Masala (Kidney Beans)", "Lentils", "1 katori (200 g)", 200f, 245, 11.4f, 34.2f, 6.5f, 8.6f, 2.8f, 490f, 510f, 48f, 3.1f, true),
        food("chole", "Chole (Chickpea Curry)", "Lentils", "1 katori (200 g)", 200f, 272, 11.2f, 36.8f, 8.9f, 8.2f, 3.5f, 520f, 420f, 62f, 3.4f, true),
        food("paneer_100g", "Fresh Paneer (Cottage Cheese)", "Dairy & Protein", "100 g", 100f, 265, 18.3f, 3.6f, 20.8f, 0f, 1.2f, 18f, 105f, 480f, 0.4f, true),
        food("paneer_tikka", "Tandoori Paneer Tikka", "Dairy & Protein", "6 pcs (160 g)", 160f, 320, 20.5f, 7.8f, 23.0f, 1.2f, 2.1f, 540f, 260f, 420f, 1.0f, true),
        food("idli_2", "Steamed Idli", "South Indian", "2 pieces (100 g)", 100f, 146, 4.6f, 29.8f, 0.7f, 1.8f, 0.5f, 280f, 86f, 18f, 0.8f, true),
        food("masala_dosa", "Masala Dosa", "South Indian", "1 dosa (180 g)", 180f, 370, 7.4f, 52.0f, 14.5f, 4.1f, 2.3f, 610f, 390f, 32f, 1.6f, true),
        food("plain_dosa", "Plain Crispy Dosa", "South Indian", "1 dosa (100 g)", 100f, 195, 4.5f, 31.2f, 5.6f, 1.6f, 0.6f, 380f, 105f, 18f, 0.8f, true),
        food("poha", "Kanda Poha (Flattened Rice)", "Breakfast", "1 plate (180 g)", 180f, 250, 4.8f, 42.0f, 6.9f, 2.9f, 1.8f, 430f, 190f, 24f, 2.4f, true),
        food("upma", "Rava Upma (Semolina)", "Breakfast", "1 bowl (180 g)", 180f, 246, 6.2f, 38.4f, 7.4f, 2.4f, 1.3f, 450f, 145f, 22f, 1.4f, true),
        food("aloo_paratha", "Aloo Paratha", "Breakfast", "1 paratha (120 g)", 120f, 295, 5.8f, 41.2f, 11.6f, 4.1f, 1.6f, 490f, 295f, 26f, 1.7f, true),
        food("curd_dahi", "Plain Curd (Dahi)", "Dairy & Protein", "1 katori (150 g)", 150f, 98, 5.4f, 6.8f, 5.2f, 0f, 6.2f, 68f, 215f, 185f, 0.1f, true),
        food("chicken_biryani", "Hyderabadi Chicken Biryani", "Meals", "1 plate (300 g)", 300f, 485, 24.5f, 54.0f, 18.2f, 2.6f, 2.5f, 890f, 410f, 58f, 2.1f, true),
        food("tandoori_chicken", "Tandoori Chicken (Skinless)", "Dairy & Protein", "150 g", 150f, 238, 34.5f, 3.2f, 9.2f, 0.4f, 1.0f, 560f, 390f, 28f, 1.4f, true),
        food("palak_paneer", "Palak Paneer", "Meals", "1 katori (200 g)", 200f, 280, 14.2f, 9.8f, 20.6f, 4.4f, 2.2f, 590f, 540f, 340f, 4.2f, true),
        food("masala_chai", "Masala Chai (With Milk & Sugar)", "Beverages", "1 cup (150 ml)", 150f, 88, 2.4f, 11.5f, 3.2f, 0f, 10.5f, 34f, 130f, 85f, 0.1f, true),
        food("sambar", "Vegetable Sambar", "South Indian", "1 katori (180 ml)", 180f, 128, 5.2f, 18.4f, 3.5f, 4.6f, 3.2f, 520f, 380f, 42f, 1.8f, true),
        food("sprouts_salad", "Moong Sprouts Salad", "Snacks", "1 bowl (120 g)", 120f, 118, 8.2f, 18.5f, 0.8f, 5.8f, 2.6f, 185f, 315f, 34f, 2.1f, true),
        food("besan_chilla", "Besan Chilla (Gram Flour Crepe)", "Breakfast", "2 chillas (120 g)", 120f, 240, 11.2f, 29.0f, 8.4f, 5.6f, 1.8f, 340f, 390f, 38f, 2.9f, true),

        // International everyday foods
        food("boiled_egg", "Boiled Whole Egg", "Dairy & Protein", "1 large (50 g)", 50f, 78, 6.3f, 0.6f, 5.3f, 0f, 0.6f, 62f, 63f, 25f, 0.6f, false, barcode = "8901000000011"),
        food("egg_whites", "Cooked Egg Whites", "Dairy & Protein", "3 whites (100 g)", 100f, 52, 10.9f, 0.7f, 0.2f, 0f, 0.7f, 166f, 163f, 7f, 0.1f, false),
        food("chicken_breast", "Grilled Chicken Breast", "Dairy & Protein", "150 g", 150f, 248, 46.5f, 0f, 5.4f, 0f, 0f, 111f, 384f, 22f, 1.5f, false),
        food("salmon_fillet", "Baked Atlantic Salmon", "Dairy & Protein", "150 g", 150f, 312, 33.2f, 0f, 18.6f, 0f, 0f, 88f, 576f, 18f, 0.8f, false),
        food("greek_yogurt", "Plain Greek Yogurt (0%)", "Dairy & Protein", "170 g cup", 170f, 100, 17.5f, 6.1f, 0.7f, 0f, 5.5f, 61f, 240f, 187f, 0.1f, false, barcode = "8901000000028"),
        food("whey_scoop", "Whey Protein Isolate", "Supplements", "1 scoop (30 g)", 30f, 115, 25.0f, 1.5f, 0.6f, 0f, 0.8f, 65f, 140f, 110f, 0.3f, false, barcode = "8901000000035"),
        food("rolled_oats", "Rolled Oats (Cooked in Water)", "Breakfast", "1 bowl (40 g dry)", 40f, 152, 5.3f, 27.4f, 2.7f, 4.0f, 0.4f, 2f, 145f, 21f, 1.7f, false, barcode = "8901000000042"),
        food("banana", "Banana", "Fruit", "1 medium (118 g)", 118f, 105, 1.3f, 27.0f, 0.4f, 3.1f, 14.4f, 1f, 422f, 6f, 0.3f, false),
        food("apple", "Apple", "Fruit", "1 medium (182 g)", 182f, 95, 0.5f, 25.1f, 0.3f, 4.4f, 18.9f, 2f, 195f, 11f, 0.2f, false),
        food("almonds", "Roasted Almonds", "Nuts & Seeds", "28 g (23 nuts)", 28f, 164, 6.0f, 6.1f, 14.2f, 3.5f, 1.2f, 1f, 208f, 76f, 1.1f, false, barcode = "8901000000059"),
        food("peanut_butter", "Natural Peanut Butter", "Nuts & Seeds", "1 tbsp (16 g)", 16f, 95, 4.0f, 3.2f, 8.1f, 1.0f, 1.4f, 68f, 105f, 8f, 0.3f, false, barcode = "8901000000066"),
        food("whole_wheat_bread", "Whole Wheat Bread", "Grains", "2 slices (56 g)", 56f, 138, 7.2f, 23.6f, 1.9f, 3.8f, 2.6f, 260f, 140f, 60f, 1.4f, false),
        food("avocado", "Fresh Avocado", "Produce", "1/2 fruit (75 g)", 75f, 120, 1.5f, 6.4f, 11.0f, 5.0f, 0.5f, 5f, 364f, 9f, 0.4f, false),
        food("broccoli", "Steamed Broccoli", "Produce", "1 cup (156 g)", 156f, 55, 3.7f, 11.2f, 0.6f, 5.1f, 2.2f, 64f, 457f, 62f, 1.0f, false),
        food("sweet_potato", "Baked Sweet Potato", "Produce", "1 medium (130 g)", 130f, 112, 2.1f, 26.2f, 0.2f, 3.9f, 5.4f, 47f, 572f, 48f, 0.8f, false),
        food("black_coffee", "Black Coffee", "Beverages", "1 mug (240 ml)", 240f, 2, 0.3f, 0f, 0f, 0f, 0f, 5f, 116f, 5f, 0f, false),
        food("milk_toned", "Toned Cow Milk", "Dairy & Protein", "1 glass (250 ml)", 250f, 150, 7.8f, 12.2f, 7.5f, 0f, 12.0f, 108f, 365f, 295f, 0.1f, false),
        food("olive_oil", "Extra Virgin Olive Oil", "Oils", "1 tbsp (14 g)", 14f, 119, 0f, 0f, 13.5f, 0f, 0f, 0f, 0f, 0f, 0.1f, false),
    )

    private fun food(
        id: String,
        name: String,
        cat: String,
        servingLabel: String,
        grams: Float,
        cal: Int,
        p: Float,
        c: Float,
        f: Float,
        fiber: Float,
        sugar: Float,
        sodium: Float,
        potassium: Float,
        calcium: Float,
        iron: Float,
        indian: Boolean,
        barcode: String? = null,
    ) = FoodItemEntity(
        id = id,
        name = name,
        category = cat,
        servingLabel = servingLabel,
        servingGrams = grams,
        calories = cal,
        proteinG = p,
        carbsG = c,
        fatG = f,
        fiberG = fiber,
        sugarG = sugar,
        sodiumMg = sodium,
        potassiumMg = potassium,
        calciumMg = calcium,
        ironMg = iron,
        barcode = barcode,
        isIndian = indian,
    )
}
