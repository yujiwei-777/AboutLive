import base64
import importlib.util
import os
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Lock

import requests
from fastapi import APIRouter, HTTPException, Response
from pydantic import BaseModel, Field, SecretStr

router = APIRouter(prefix='/campus')
plugins = {}
lock = Lock()


def plugin(name):
    root = os.getenv('ABOUTLIVE_BOT_DIR')
    if not root:
        raise HTTPException(503, '尚未配置本地 Bot 目录')
    with lock:
        if name in plugins:
            return plugins[name]
        try:
            import nonebot
            if not plugins:
                nonebot.init(log_level='ERROR')
            path = Path(root) / 'src' / 'plugins' / (name + '.py')
            spec = importlib.util.spec_from_file_location(name, path)
            module = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(module)
            plugins[name] = module
            return module
        except Exception:
            raise HTTPException(503, '插件加载失败，请检查目录及 Python 依赖') from None


class Room(BaseModel):
    building: str = Field(min_length=1, max_length=40)
    room: str = Field(pattern=r'^[a-zA-Z0-9-]{1,12}$')


@router.get('/buildings')
def buildings():
    return list(plugin('elebot').BUILDING_MAP)


@router.post('/electricity')
def electricity(data: Room):
    mod = plugin('elebot')
    building = mod.BUILDING_MAP.get(data.building)
    if not building:
        raise HTTPException(400, '请选择楼栋')

    def balance(key):
        if not key:
            return '无单独电表'
        result = mod.query_electricity(key, data.room)
        # The legacy plugin can include upstream URLs in error strings.
        return result.split('剩余电量：', 1)[1][:60] if '剩余电量：' in result else '未查到电量'

    try:
        return {'main': balance(building), 'ac': balance(mod.AIR_CONDITIONING_MAP.get(building))}
    except Exception:
        raise HTTPException(502, '校内电费服务不可用') from None


class Student(BaseModel):
    username: str = Field(pattern=r'^[a-zA-Z0-9]{4,24}$')
    password: SecretStr = Field(min_length=1, max_length=128)


@router.post('/timetable')
def timetable(data: Student, response: Response):
    mod = plugin('kebiao')
    response.headers['Cache-Control'] = 'no-store'
    # The legacy writer takes its output directory from a module global.
    with lock, TemporaryDirectory() as tmp:
        previous = mod.DATA_DIR
        mod.DATA_DIR = tmp
        try:
            result = mod.get_timetable_screenshot_optimized(data.username, data.password.get_secret_value())
            path = Path(result['screenshot_info']['path']).resolve()
            if path.parent != Path(tmp).resolve() or path.suffix != '.png' or path.stat().st_size > 8000000:
                raise ValueError()
            return {'image': 'data:image/png;base64,' + base64.b64encode(path.read_bytes()).decode()}
        except Exception:
            raise HTTPException(502, '课表查询失败，请检查校内网络、学号及 Edge 环境') from None
        finally:
            mod.DATA_DIR = previous


class Prompt(BaseModel):
    prompt: str = Field(min_length=1, max_length=1500)


@router.post('/ai')
def generate(data: Prompt):
    try:
        result = requests.post('http://127.0.0.1:11434/api/chat', json={
            'model': os.getenv('OLLAMA_DEFAULT_MODEL', 'qwen2:7b'), 'stream': False,
            'messages': [{'role': 'user', 'content': data.prompt}],
        }, timeout=(3, 90))
        result.raise_for_status()
        return {'content': result.json()['message']['content']}
    except (requests.RequestException, ValueError, KeyError, TypeError):
        raise HTTPException(503, '请启动本机 Ollama 并检查模型配置') from None
