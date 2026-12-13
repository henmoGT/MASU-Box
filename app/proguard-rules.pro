# 正式打包开启「代码优化 (R8)」后本文件才生效，调试运行不受影响；默认无需修改。
# 常见写法：
#   -keep class com.example.MyClass { *; }          # 整个类保留（类名与成员不改名）
#   -keepclassmembers class com.example.Data { *; }  # 只保留成员（序列化字段名常用）
#   -dontwarn com.example.**                         # 忽略指定包的缺失类告警
