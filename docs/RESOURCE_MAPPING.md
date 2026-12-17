# Resource mapping: Paymaster 9.5 icon keys -> Tabler Icons

Every icon key Paymaster 9.5 stores against a category or account, matched to the Tabler
Icons replacement used for it. Generated from `tools/icons/icon_keys.csv`, the input to
`tools/icons/generate_icons.py` — that script is the source of truth; this table is a reading
copy. Only the key names came from Paymaster (the strings its backups store); the Tabler icon
chosen for each is this project's own, independent match, picked by what the key's name means.

The `picker` grouping below (`none`, `account`, `category:1`..`category:9`) mirrors how Paymaster
9.5 itself grouped these keys across its own multi-page icon picker; this app currently offers
its category icon picker as one flat grid, so the `category:N` split is provenance only, not a
UI grouping in this app.


## No-icon placeholder (5)

| Paymaster key | Tabler icon |
|---|---|
| `NONE` | circle-dashed |
| `IC_REMOVED_CATEGORIES` | list-details |
| `IC_COLLAPSE` | chevron-up |
| `IC_EXPAND` | chevron-down |
| `IC_DIVIDER` | minus |

## Account icon picker (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_BANK_CARD_1` | credit-card |
| `IC_BANK_CARD_2` | credit-card-pay |
| `IC_WALLET` | wallet |
| `IC_PURSE_1` | wallet |
| `IC_PURSE_2` | shopping-bag |
| `IC_INVALID_NAME` | at |
| `IC_E` | currency-euro |
| `IC_MONEY_1` | cash-banknote |
| `IC_MONEY_2` | cash |
| `IC_1` | coin |
| `IC_MAN_1` | user |
| `IC_WOMAN_1` | user-circle |
| `IC_COIN_KEEPER_1` | pig-money |
| `IC_BANK_1` | building-bank |
| `IC_BANK_3` | building-skyscraper |
| `IC_SAFE_BOX_1` | vault |
| `IC_SAFE_BOX_2` | box-seam |
| `IC_STOK_1` | certificate |
| `IC_SUITCASE_1` | briefcase |
| `IC_SUITCASE_2` | briefcase-2 |

## Category icon picker — page 3 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_KEYBORD_ANTENA` | antenna |
| `IC_KEYBORD_BABY` | horse-toy |
| `IC_KEYBORD_BASKET` | basket |
| `IC_KEYBORD_CAR` | car |
| `IC_KEYBORD_CITY_TRANSPOR` | bus |
| `IC_KEYBORD_CLOTH` | hanger |
| `IC_KEYBORD_DROP` | droplet |
| `IC_KEYBORD_ENTERTAIMNT` | building-carousel |
| `IC_KEYBORD_FOOD` | paper-bag |
| `IC_KEYBORD_FUEL` | gas-station |
| `IC_KEYBORD_GIFT` | gift |
| `IC_KEYBORD_HOUSE` | home |
| `IC_KEYBORD_MOTOCIRCLE` | scooter |
| `IC_KEYBORD_PALM` | beach |
| `IC_KEYBORD_PETS` | paw |
| `IC_KEYBORD_PILS` | pill |
| `IC_KEYBORD_REPAIR` | settings |
| `IC_KEYBORD_RESTORAN` | tools-kitchen-2 |
| `IC_KEYBORD_SPORT` | barbell |
| `IC_KEYBORD_TV` | device-tv-old |

## Category icon picker — page 7 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_BURGER` | burger |
| `IC_CHAIR` | armchair |
| `IC_TSHIRT` | shirt |
| `IC_MAIL` | at |
| `IC_PHONE` | device-mobile |
| `IC_HOUSE` | home-2 |
| `IC_PLAIN` | plane |
| `IC_TRAIN` | train |
| `IC_BOOK` | book |
| `IC_LOSTMONEY` | receipt-off |
| `IC_FAMILY` | users-group |
| `IC_LAUNDRY` | wash-machine |
| `IC_VIDEOGAME` | device-gamepad-2 |
| `IC_CARWASH` | car |
| `IC_FIRE` | flame |
| `IC_BRUSH` | brush |
| `IC_ALCOHOL` | bottle |
| `IC_SIGARRETS` | smoking |
| `IC_GYM` | stretching |
| `IC_VELOBIKE` | bike |

## Category icon picker — page 4 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_COMPUTER_2` | device-desktop |
| `IC_PRINTER` | printer |
| `IC_CALCULATOR` | calculator |
| `IC_TIE` | tie |
| `IC_CLOCK` | clock |
| `IC_PENCILS` | pencil |
| `IC_BRUSH_2` | paint |
| `IC_MUSIC_2` | music |
| `IC_MICROPHONE_2` | microphone |
| `IC_CAMERA` | camera |
| `IC_MIRROR` | mood-smile |
| `IC_MANICURE` | perfume |
| `IC_HAIRCUT` | scissors |
| `IC_DIAMOND` | diamond |
| `IC_RING_WITH_STONE` | diamond |
| `IC_MEDICINE_2` | heartbeat |
| `IC_STETHOSCOPE` | stethoscope |
| `IC_STUDY` | school |
| `IC_REPAIR_BRUSH` | brush |
| `IC_REPAIR_ROLLER` | paint |

## Category icon picker — page 5 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_TOY_1` | horse-toy |
| `IC_TOY_2` | mood-kid |
| `IC_BABY_CARRIAGE` | baby-carriage |
| `IC_GIFT_2` | gift |
| `IC_CANDY` | candy |
| `IC_CUP_OF_COFFEE` | coffee |
| `IC_WINEGLASS` | glass-full |
| `IC_CAKE` | cake |
| `IC_REFRIGERATOR` | fridge |
| `IC_FLOWER_2` | flower |
| `IC_VEHICLE_2` | car-suv |
| `IC_MOTORCYCLE` | motorbike |
| `IC_BALL_BASKETBALL` | ball-basketball |
| `IC_BALL_SOCCER` | ball-football |
| `IC_DUMBELL` | barbell |
| `IC_FILM_TAPE` | movie |
| `IC_VIDEO_CAMERA_1` | video |
| `IC_VIDEO_CAMERA_2` | camera-selfie |
| `IC_TAXI_2` | car |
| `IC_TAG_3` | tag |

## Category icon picker — page 8 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_CIRCLE_LINE` | circle |
| `IC_TRIANGLE_LINE` | triangle |
| `IC_SQUARE_LINE` | square |
| `IC_PENTAGON_LINE` | pentagon |
| `IC_HEXAGON_LINE` | hexagon |
| `IC_CIRCLE_FULL` | point |
| `IC_OVAL_LINE` | oval |
| `IC_TRIANGLE_LEFT_LINE` | triangle |
| `IC_RHOMBUS_LINE` | square-rotated |
| `IC_PLUS_ROUNDED_LINE` | square-plus |
| `IC_CIRCLE_FILL` | circle (filled) |
| `IC_TRIANGLE_FILL` | triangle (filled) |
| `IC_SQUARE_FILL` | square (filled) |
| `IC_PENTAGON_FILL` | pentagon (filled) |
| `IC_HEXAGON_FILL` | hexagon (filled) |
| `IC_CIRCLE_STROKE` | point (filled) |
| `IC_OVAL_FILL` | oval (filled) |
| `IC_TRIANGLE_LEFT_FILL` | triangle (filled) |
| `IC_RHOMBUS_FILL` | square-rotated (filled) |
| `IC_PLUS_ROUNDED_FILL` | square-plus |

## Category icon picker — page 9 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_STAR_LINE` | star |
| `IC_TRIANGLE_INVERTED_LINE` | triangle-inverted |
| `IC_RECTANGLE_LINE` | rectangle |
| `IC_RECTANGLE_CUT_1_CORNER_LINE` | rectangle |
| `IC_RECTANGLE_CUT_2_CORNERS_LINE` | rectangle |
| `IC_SQUARE_CUT_2_CORNERS_LINE` | square |
| `IC_MOON_LINE` | moon |
| `IC_TRIANGLE_RIGHT_LINE` | triangle |
| `IC_PARALLELOGRAM_LINE` | rectangle |
| `IC_PLUS_LINE` | plus |
| `IC_STAR_FILL` | star (filled) |
| `IC_TRIANGLE_INVERTED_FILL` | triangle-inverted (filled) |
| `IC_RECTANGLE_FILL` | rectangle (filled) |
| `IC_RECTANGLE_CUT_1_CORNER_FILL` | rectangle (filled) |
| `IC_RECTANGLE_CUT_2_CORNERS_FILL` | rectangle (filled) |
| `IC_SQUARE_CUT_2_CORNERS_FILL` | square (filled) |
| `IC_TRIANGLE_RIGHT_FILL` | triangle (filled) |
| `IC_MOON_FILL` | moon (filled) |
| `IC_PARALLELOGRAM_FILL` | rectangle (filled) |
| `IC_PLUS_FILL` | plus |

## Category icon picker — page 1 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_AUTO_PASSENGER_CAR_2` | car |
| `IC_AUTO_PASSENGER_CAR_1` | car-suv |
| `IC_AUTO_MOTORCYCLE_2_1` | scooter |
| `IC_AUTO_BUS_2` | bus |
| `IC_AUTO_TRUCK_1_1` | truck-delivery |
| `IC_AUTO_REPAIRS` | tool |
| `IC_AUTO_CAR_WASH_1` | car |
| `IC_AUTO_PARKING` | parking |
| `IC_AUTO_TOLL_ROAD` | road |
| `IC_AUTO_TRUCK_1` | truck |
| `IC_AUTO_ENGINE_OIL` | droplet |
| `IC_AUTO_GEARBOX_OIL` | droplet-half-2 |
| `IC_AUTO_AGGREGATOR_BELTS` | settings-2 |
| `IC_AUTO_BRAKE_DISCS` | disc |
| `IC_AUTO_BRAKE_PADS` | rectangle |
| `IC_AUTO_CANDY_2` | candy |
| `IC_AUTO_PLUG_ELECTR_1` | plug |
| `IC_AUTO_SPRINGS` | spiral |
| `IC_AUTO_BATTERY_1` | battery-automotive |
| `IC_AUTO_CAR_CLEANING` | spray |

## Category icon picker — page 2 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_AUTO_VEHICLE_2` | car-suv |
| `IC_AUTO_CAR` | car |
| `IC_AUTO_MOTORCYCLE` | motorbike |
| `IC_AUTO_MOTORCYCLE_2` | scooter |
| `IC_AUTO_CITY_TRANSPORT` | bus |
| `IC_AUTO_FUEL` | gas-station |
| `IC_AUTO_REPAIR` | settings |
| `IC_AUTO_CAR_WASH` | car |
| `IC_AUTO_DROP` | droplet |
| `IC_AUTO_BRUSH` | brush |
| `IC_AUTO_MAN` | user |
| `IC_AUTO_WOMAN` | user-circle |
| `IC_AUTO_VIDEO_CAMERA` | video |
| `IC_AUTO_TAXI_2` | car |
| `IC_AUTO_TAG_3` | tag |
| `IC_AUTO_1` | coin |
| `IC_AUTO_MONEY_1` | cash-banknote |
| `IC_AUTO_STOK_1` | certificate |
| `IC_AUTO_SUITCASE_1` | briefcase |
| `IC_AUTO_BANK_1` | building-bank |

## Category icon picker — page 6 (20)

| Paymaster key | Tabler icon |
|---|---|
| `IC_SOCKET` | plug-connected |
| `IC_GAS_STOVE` | flame |
| `IC_WATER_TAP` | droplet (filled) |
| `IC_HEAT_RADIATOR` | temperature |
| `IC_PLATES` | tools-kitchen |
| `IC_TEA_CUP` | cup |
| `IC_FORK` | tools-kitchen-2 |
| `IC_SPOON` | soup |
| `IC_CANDY_2` | candy |
| `IC_CABBAGE` | salad |
| `IC_CHERRY` | cherry |
| `IC_BROOM` | brush |
| `IC_DETERGENT` | bottle |
| `IC_BOTTLE` | bottle |
| `IC_BOOT` | shoe |
| `IC_WOMEN_SHOE` | shoe |
| `IC_TOOTH` | dental |
| `IC_WINEGLASS_2` | glass-full |
| `IC_SPEAKER` | device-speaker |
| `IC_COAT` | jacket |

## UI icons

Menu, toolbar and chrome icons (not tied to a Paymaster key) are listed in `tools/icons/ui_icons.csv` — 31 Tabler icons for navigation, add/edit/delete, search, sort, and similar actions.

