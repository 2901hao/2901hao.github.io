using System;
using System.Collections.Generic;
using System.IO;

namespace Ssy2901
{
    /// <summary>很小的设置文件：%LOCALAPPDATA%\2901班\settings.txt，每行 键=值</summary>
    static class Settings
    {
        static readonly string File_ = Path.Combine(Log.Dir, "settings.txt");
        static Dictionary<string, string> map;

        static void Load()
        {
            map = new Dictionary<string, string>();
            try
            {
                foreach (var line in File.ReadAllLines(File_))
                {
                    int i = line.IndexOf('=');
                    if (i > 0) map[line.Substring(0, i)] = line.Substring(i + 1);
                }
            }
            catch { }
        }

        public static string Get(string key, string def)
        {
            if (map == null) Load();
            string v;
            return map.TryGetValue(key, out v) ? v : def;
        }

        public static bool GetBool(string key, bool def) { return Get(key, def ? "1" : "0") == "1"; }

        public static void Set(string key, string value)
        {
            if (map == null) Load();
            map[key] = value;
            try
            {
                Directory.CreateDirectory(Log.Dir);
                var lines = new List<string>();
                foreach (var kv in map) lines.Add(kv.Key + "=" + kv.Value);
                File.WriteAllLines(File_, lines.ToArray());
            }
            catch { }
        }

        public static void SetBool(string key, bool v) { Set(key, v ? "1" : "0"); }
    }
}
