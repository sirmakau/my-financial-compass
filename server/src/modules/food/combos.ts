export interface MealCombo {
  id: string;
  name: string;
  mealType: "breakfast" | "lunch" | "supper";
  category: "survival" | "fast" | "healthy" | "luxury" | "street" | "gym";
  cost: number;
  items: string[];
}

export const MEAL_COMBOS: MealCombo[] = [
  {
    "id": "combo-1",
    "name": "Tea + 3 Mandazis",
    "mealType": "breakfast",
    "category": "survival",
    "cost": 30,
    "items": [
      "Tea",
      "Mandazi"
    ]
  },
  {
    "id": "combo-2",
    "name": "Tea + 2 Chapatis",
    "mealType": "breakfast",
    "category": "survival",
    "cost": 40,
    "items": [
      "Tea",
      "Chapati"
    ]
  },
  {
    "id": "combo-3",
    "name": "Egg + 2 Chapatis",
    "mealType": "breakfast",
    "category": "gym",
    "cost": 60,
    "items": [
      "Egg",
      "Chapati"
    ]
  },
  {
    "id": "combo-4",
    "name": "Tea + Sweet Potatoes",
    "mealType": "breakfast",
    "category": "healthy",
    "cost": 50,
    "items": [
      "Tea",
      "Sweet Potatoes"
    ]
  },
  {
    "id": "combo-5",
    "name": "Tea + Arrowroots",
    "mealType": "breakfast",
    "category": "healthy",
    "cost": 50,
    "items": [
      "Tea",
      "Arrowroots"
    ]
  },
  {
    "id": "combo-6",
    "name": "Noodles",
    "mealType": "breakfast",
    "category": "fast",
    "cost": 40,
    "items": [
      "Noodles"
    ]
  },
  {
    "id": "combo-7",
    "name": "Noodles + Egg",
    "mealType": "breakfast",
    "category": "fast",
    "cost": 60,
    "items": [
      "Noodles",
      "Egg"
    ]
  },
  {
    "id": "combo-8",
    "name": "Smokie + Chapati",
    "mealType": "breakfast",
    "category": "street",
    "cost": 80,
    "items": [
      "Smokie",
      "Chapati"
    ]
  },
  {
    "id": "combo-9",
    "name": "Sausage + Chapati",
    "mealType": "breakfast",
    "category": "street",
    "cost": 90,
    "items": [
      "Sausage",
      "Chapati"
    ]
  },
  {
    "id": "combo-10",
    "name": "Tea + 3 Mandazis + Egg",
    "mealType": "breakfast",
    "category": "gym",
    "cost": 50,
    "items": [
      "Tea",
      "Mandazi",
      "Egg"
    ]
  },
  {
    "id": "combo-11",
    "name": "Tea + Bread",
    "mealType": "breakfast",
    "category": "survival",
    "cost": 65,
    "items": [
      "Tea",
      "Bread"
    ]
  },
  {
    "id": "combo-12",
    "name": "Ugali + Sukuma",
    "mealType": "lunch",
    "category": "survival",
    "cost": 20,
    "items": [
      "Ugali",
      "Sukuma Wiki"
    ]
  },
  {
    "id": "combo-13",
    "name": "Ugali + Spinach",
    "mealType": "lunch",
    "category": "survival",
    "cost": 20,
    "items": [
      "Ugali",
      "Spinach"
    ]
  },
  {
    "id": "combo-14",
    "name": "Ugali + Beans",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 40,
    "items": [
      "Ugali",
      "Beans"
    ]
  },
  {
    "id": "combo-15",
    "name": "Ugali + Ndengu",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 40,
    "items": [
      "Ugali",
      "Ndengu"
    ]
  },
  {
    "id": "combo-16",
    "name": "Ugali + Kamande",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 40,
    "items": [
      "Ugali",
      "Kamande"
    ]
  },
  {
    "id": "combo-17",
    "name": "Ugali + Omena",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 60,
    "items": [
      "Ugali",
      "Omena"
    ]
  },
  {
    "id": "combo-18",
    "name": "Ugali + Beef",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 150,
    "items": [
      "Ugali",
      "Beef"
    ]
  },
  {
    "id": "combo-19",
    "name": "Ugali + Chicken Soup",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 250,
    "items": [
      "Ugali",
      "Chicken Soup"
    ]
  },
  {
    "id": "combo-20",
    "name": "Ugali + Tilapia",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 200,
    "items": [
      "Ugali",
      "Tilapia"
    ]
  },
  {
    "id": "combo-21",
    "name": "Ugali + Nyama Choma",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 500,
    "items": [
      "Ugali",
      "Nyama Choma"
    ]
  },
  {
    "id": "combo-22",
    "name": "Ugali + Beans + Sukuma",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 60,
    "items": [
      "Ugali",
      "Beans",
      "Sukuma Wiki"
    ]
  },
  {
    "id": "combo-23",
    "name": "Ugali + Ndengu + Sukuma",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 60,
    "items": [
      "Ugali",
      "Ndengu",
      "Sukuma Wiki"
    ]
  },
  {
    "id": "combo-24",
    "name": "Ugali + Kamande + Sukuma",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 60,
    "items": [
      "Ugali",
      "Kamande",
      "Sukuma Wiki"
    ]
  },
  {
    "id": "combo-25",
    "name": "Ugali + 2 Eggs",
    "mealType": "lunch",
    "category": "gym",
    "cost": 40,
    "items": [
      "Ugali",
      "Egg",
      "Egg"
    ]
  },
  {
    "id": "combo-26",
    "name": "Rice + Sukuma",
    "mealType": "lunch",
    "category": "survival",
    "cost": 20,
    "items": [
      "Rice",
      "Sukuma Wiki"
    ]
  },
  {
    "id": "combo-27",
    "name": "Rice + Spinach",
    "mealType": "lunch",
    "category": "survival",
    "cost": 10,
    "items": [
      "Rice",
      "Spinach"
    ]
  },
  {
    "id": "combo-28",
    "name": "Rice + Beans",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 40,
    "items": [
      "Rice",
      "Beans"
    ]
  },
  {
    "id": "combo-29",
    "name": "Rice + Ndengu",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 40,
    "items": [
      "Rice",
      "Ndengu"
    ]
  },
  {
    "id": "combo-30",
    "name": "Rice + Kamande",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 40,
    "items": [
      "Rice",
      "Kamande"
    ]
  },
  {
    "id": "combo-31",
    "name": "Rice + Egg",
    "mealType": "lunch",
    "category": "survival",
    "cost": 20,
    "items": [
      "Rice",
      "Egg"
    ]
  },
  {
    "id": "combo-32",
    "name": "Rice + 2 Eggs",
    "mealType": "lunch",
    "category": "gym",
    "cost": 40,
    "items": [
      "Rice",
      "Egg",
      "Egg"
    ]
  },
  {
    "id": "combo-33",
    "name": "Rice + Omena",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 60,
    "items": [
      "Rice",
      "Omena"
    ]
  },
  {
    "id": "combo-34",
    "name": "Rice + Beans + Sukuma",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 60,
    "items": [
      "Rice",
      "Beans",
      "Sukuma Wiki"
    ]
  },
  {
    "id": "combo-35",
    "name": "Rice + Ndengu + Sukuma",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 60,
    "items": [
      "Rice",
      "Ndengu",
      "Sukuma Wiki"
    ]
  },
  {
    "id": "combo-36",
    "name": "Rice + Kamande + Sukuma",
    "mealType": "lunch",
    "category": "healthy",
    "cost": 60,
    "items": [
      "Rice",
      "Kamande",
      "Sukuma Wiki"
    ]
  },
  {
    "id": "combo-37",
    "name": "Rice + Beef",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 150,
    "items": [
      "Rice",
      "Beef"
    ]
  },
  {
    "id": "combo-38",
    "name": "Rice + Chicken Soup",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 250,
    "items": [
      "Rice",
      "Chicken Soup"
    ]
  },
  {
    "id": "combo-39",
    "name": "Rice + Tilapia",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 200,
    "items": [
      "Rice",
      "Tilapia"
    ]
  },
  {
    "id": "combo-40",
    "name": "Rice + Nyama Choma",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 500,
    "items": [
      "Rice",
      "Nyama Choma"
    ]
  },
  {
    "id": "combo-41",
    "name": "Rice + Mutura",
    "mealType": "lunch",
    "category": "street",
    "cost": 50,
    "items": [
      "Rice",
      "Mutura"
    ]
  },
  {
    "id": "combo-42",
    "name": "Rice + Smokie",
    "mealType": "lunch",
    "category": "street",
    "cost": 40,
    "items": [
      "Rice",
      "Smokie"
    ]
  },
  {
    "id": "combo-43",
    "name": "Rice + Sausage",
    "mealType": "lunch",
    "category": "street",
    "cost": 50,
    "items": [
      "Rice",
      "Sausage"
    ]
  },
  {
    "id": "combo-44",
    "name": "Pilau",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 200,
    "items": [
      "Pilau"
    ]
  },
  {
    "id": "combo-45",
    "name": "Mukimo",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 200,
    "items": [
      "Mukimo"
    ]
  },
  {
    "id": "combo-46",
    "name": "Matoke",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 200,
    "items": [
      "Matoke"
    ]
  },
  {
    "id": "combo-47",
    "name": "Chicken + Chapati",
    "mealType": "lunch",
    "category": "luxury",
    "cost": 290,
    "items": [
      "Chicken",
      "Chapati"
    ]
  },
  {
    "id": "combo-48",
    "name": "Chapati Only",
    "mealType": "supper",
    "category": "survival",
    "cost": 40,
    "items": [
      "Chapati"
    ]
  },
  {
    "id": "combo-49",
    "name": "Chapati + Beans",
    "mealType": "supper",
    "category": "healthy",
    "cost": 80,
    "items": [
      "Chapati",
      "Beans"
    ]
  },
  {
    "id": "combo-50",
    "name": "Chapati + Ndengu",
    "mealType": "supper",
    "category": "healthy",
    "cost": 80,
    "items": [
      "Chapati",
      "Ndengu"
    ]
  },
  {
    "id": "combo-51",
    "name": "Chapati + Kamande",
    "mealType": "supper",
    "category": "healthy",
    "cost": 80,
    "items": [
      "Chapati",
      "Kamande"
    ]
  },
  {
    "id": "combo-52",
    "name": "Chapati + Egg",
    "mealType": "supper",
    "category": "gym",
    "cost": 60,
    "items": [
      "Chapati",
      "Egg"
    ]
  },
  {
    "id": "combo-53",
    "name": "Chapati + 2 Eggs",
    "mealType": "supper",
    "category": "gym",
    "cost": 80,
    "items": [
      "Chapati",
      "Egg",
      "Egg"
    ]
  },
  {
    "id": "combo-54",
    "name": "Chapati + Beef",
    "mealType": "supper",
    "category": "luxury",
    "cost": 190,
    "items": [
      "Chapati",
      "Beef"
    ]
  },
  {
    "id": "combo-55",
    "name": "Chapati + Chicken Soup",
    "mealType": "supper",
    "category": "luxury",
    "cost": 290,
    "items": [
      "Chapati",
      "Chicken Soup"
    ]
  },
  {
    "id": "combo-56",
    "name": "Chapati + Tilapia",
    "mealType": "supper",
    "category": "luxury",
    "cost": 240,
    "items": [
      "Chapati",
      "Tilapia"
    ]
  },
  {
    "id": "combo-57",
    "name": "Chapati + Smokie",
    "mealType": "supper",
    "category": "street",
    "cost": 80,
    "items": [
      "Chapati",
      "Smokie"
    ]
  },
  {
    "id": "combo-58",
    "name": "Chapati + Sausage",
    "mealType": "supper",
    "category": "street",
    "cost": 90,
    "items": [
      "Chapati",
      "Sausage"
    ]
  },
  {
    "id": "combo-59",
    "name": "Chapati + Mutura",
    "mealType": "supper",
    "category": "street",
    "cost": 90,
    "items": [
      "Chapati",
      "Mutura"
    ]
  },
  {
    "id": "combo-60",
    "name": "Sweet Potatoes",
    "mealType": "supper",
    "category": "healthy",
    "cost": 50,
    "items": [
      "Sweet Potatoes"
    ]
  },
  {
    "id": "combo-61",
    "name": "Arrowroots",
    "mealType": "supper",
    "category": "healthy",
    "cost": 50,
    "items": [
      "Arrowroots"
    ]
  },
  {
    "id": "combo-62",
    "name": "Sweet Potatoes + Egg",
    "mealType": "supper",
    "category": "gym",
    "cost": 70,
    "items": [
      "Sweet Potatoes",
      "Egg"
    ]
  },
  {
    "id": "combo-63",
    "name": "Arrowroots + Egg",
    "mealType": "supper",
    "category": "gym",
    "cost": 70,
    "items": [
      "Arrowroots",
      "Egg"
    ]
  },
  {
    "id": "combo-64",
    "name": "Sweet Potatoes + Tea",
    "mealType": "supper",
    "category": "healthy",
    "cost": 50,
    "items": [
      "Sweet Potatoes",
      "Tea"
    ]
  },
  {
    "id": "combo-65",
    "name": "Arrowroots + Tea",
    "mealType": "supper",
    "category": "healthy",
    "cost": 50,
    "items": [
      "Arrowroots",
      "Tea"
    ]
  },
  {
    "id": "combo-66",
    "name": "Noodles (Supper)",
    "mealType": "supper",
    "category": "fast",
    "cost": 40,
    "items": [
      "Noodles"
    ]
  },
  {
    "id": "combo-67",
    "name": "Noodles + Egg (Supper)",
    "mealType": "supper",
    "category": "fast",
    "cost": 60,
    "items": [
      "Noodles",
      "Egg"
    ]
  },
  {
    "id": "combo-68",
    "name": "Noodles + 2 Eggs",
    "mealType": "supper",
    "category": "fast",
    "cost": 80,
    "items": [
      "Noodles",
      "Egg",
      "Egg"
    ]
  },
  {
    "id": "combo-69",
    "name": "Noodles + Smokie",
    "mealType": "supper",
    "category": "fast",
    "cost": 80,
    "items": [
      "Noodles",
      "Smokie"
    ]
  },
  {
    "id": "combo-70",
    "name": "Noodles + Sausage",
    "mealType": "supper",
    "category": "fast",
    "cost": 90,
    "items": [
      "Noodles",
      "Sausage"
    ]
  },
  {
    "id": "combo-71",
    "name": "Noodles + Mutura",
    "mealType": "supper",
    "category": "fast",
    "cost": 90,
    "items": [
      "Noodles",
      "Mutura"
    ]
  },
  {
    "id": "combo-72",
    "name": "Chips",
    "mealType": "supper",
    "category": "street",
    "cost": 130,
    "items": [
      "Chips"
    ]
  },
  {
    "id": "combo-73",
    "name": "Chips + Smokie",
    "mealType": "supper",
    "category": "street",
    "cost": 170,
    "items": [
      "Chips",
      "Smokie"
    ]
  },
  {
    "id": "combo-74",
    "name": "Chips + Sausage",
    "mealType": "supper",
    "category": "street",
    "cost": 180,
    "items": [
      "Chips",
      "Sausage"
    ]
  },
  {
    "id": "combo-75",
    "name": "Chips + Egg",
    "mealType": "supper",
    "category": "street",
    "cost": 150,
    "items": [
      "Chips",
      "Egg"
    ]
  },
  {
    "id": "combo-76",
    "name": "Chips + Mutura",
    "mealType": "supper",
    "category": "street",
    "cost": 180,
    "items": [
      "Chips",
      "Mutura"
    ]
  },
  {
    "id": "combo-77",
    "name": "Smokie Pasua",
    "mealType": "supper",
    "category": "street",
    "cost": 40,
    "items": [
      "Smokie"
    ]
  },
  {
    "id": "combo-78",
    "name": "Sausage",
    "mealType": "supper",
    "category": "street",
    "cost": 50,
    "items": [
      "Sausage"
    ]
  },
  {
    "id": "combo-79",
    "name": "Mutura",
    "mealType": "supper",
    "category": "street",
    "cost": 50,
    "items": [
      "Mutura"
    ]
  },
  {
    "id": "combo-80",
    "name": "Samosa",
    "mealType": "supper",
    "category": "street",
    "cost": 60,
    "items": [
      "Samosa"
    ]
  }
];
