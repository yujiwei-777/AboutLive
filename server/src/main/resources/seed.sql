INSERT INTO members(id,nickname) SELECT 1,'林间' WHERE NOT EXISTS (SELECT 1 FROM members WHERE id=1);
INSERT INTO members(id,nickname) SELECT 2,'小满' WHERE NOT EXISTS (SELECT 1 FROM members WHERE id=2);
INSERT INTO members(id,nickname) SELECT 3,'远山' WHERE NOT EXISTS (SELECT 1 FROM members WHERE id=3);
INSERT INTO posts(id,member_id,content,topic,cover)
SELECT 1,3,'沿着湖边跑完五公里，刚好赶上路灯一盏盏亮起来。','运动','lake' WHERE NOT EXISTS (SELECT 1 FROM posts WHERE id=1);
INSERT INTO posts(id,member_id,content,topic,cover)
SELECT 2,2,'今天的自习搭子，是窗边一整排摇晃的树影。','自习室','library' WHERE NOT EXISTS (SELECT 1 FROM posts WHERE id=2);
INSERT INTO posts(id,member_id,content,topic,cover)
SELECT 3,1,'下课后绕了远路，捡到一场橘子色的日落。','校园随拍','sunset' WHERE NOT EXISTS (SELECT 1 FROM posts WHERE id=3);
