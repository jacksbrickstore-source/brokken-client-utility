"""Downloads the newest Fabric version of each mod, and what it needs, from Modrinth. Usage: get-mods.py folder mod mod ..."""
import json, pathlib, sys, urllib.parse, urllib.request

folder = pathlib.Path(sys.argv[1])
folder.mkdir(exist_ok=True)
GAMES, SKIP = ["26.4.1", "26.4"], {"P7dR8mSH"}  # Fabric API is already there
todo, done = list(sys.argv[2:]), set()


def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "brokken-client-utility tests"}))


while todo:
    mod = todo.pop(0)
    if mod in done or mod in SKIP:
        continue
    done.add(mod)
    query = urllib.parse.urlencode({"loaders": '["fabric"]', "game_versions": json.dumps(GAMES)})
    try:
        versions = json.load(get(f"https://api.modrinth.com/v2/project/{mod}/version?{query}"))
    except OSError as e:
        print("NOT FOUND", mod, e)
        continue
    versions = [v for v in versions if GAMES[0] in v["game_versions"]] or versions
    if not versions:
        print("NO VERSION", mod)
        continue
    version = versions[0]
    if version["project_id"] in done and version["project_id"] != mod:
        continue
    done.add(version["project_id"])
    file = next((f for f in version["files"] if f["primary"]), version["files"][0])
    (folder / file["filename"]).write_bytes(get(file["url"]).read())
    print("GOT", mod, file["filename"])
    todo += [d["project_id"] for d in version["dependencies"] if d["dependency_type"] == "required" and d["project_id"]]
