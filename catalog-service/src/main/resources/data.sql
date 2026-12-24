INSERT INTO categories(name) SELECT '同城服务' WHERE NOT EXISTS(SELECT 1 FROM categories WHERE name='同城服务');
INSERT INTO categories(name) SELECT '闲置交易' WHERE NOT EXISTS(SELECT 1 FROM categories WHERE name='闲置交易');
INSERT INTO listings(category_id,title,city,address,seller,price,stock,description,status) SELECT 1,'周末摄影体验','杭州','西湖区','小林',89.00,12,'城市街景摄影体验，预约后联系商家。','上架' WHERE NOT EXISTS(SELECT 1 FROM listings WHERE title='周末摄影体验');
INSERT INTO listings(category_id,title,city,address,seller,price,stock,description,status) SELECT 2,'桌面阅读灯','杭州','拱墅区','小周',45.00,5,'闲置台灯，功能正常。','上架' WHERE NOT EXISTS(SELECT 1 FROM listings WHERE title='桌面阅读灯');
