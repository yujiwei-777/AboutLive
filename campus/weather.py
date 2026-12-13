import os

import requests
from fastapi import FastAPI, HTTPException, Query
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.middleware.trustedhost import TrustedHostMiddleware
from bridge import router

app = FastAPI(title="AboutLive Campus")
app.add_middleware(TrustedHostMiddleware, allowed_hosts=['localhost', '127.0.0.1', 'testserver'])
app.include_router(router)


@app.exception_handler(RequestValidationError)
async def invalid_input(request, exc):
    return JSONResponse({'detail': '请检查输入格式'}, status_code=422)


@app.get("/campus/weather")
def weather(location: str = Query(min_length=1, max_length=30)):
    key = os.getenv("JUHE_WEATHER_KEY")
    if not key:
        raise HTTPException(503, "天气服务未配置")
    try:
        response = requests.get(
            "https://apis.juhe.cn/simpleWeather/query",
            params={"city": location.strip(), "key": key},
            timeout=(3, 5),
        )
        response.raise_for_status()
        result = response.json()["result"]
        now = result["realtime"]
        lines = [f"{location}   {now['info']}   {now['temperature']}℃   湿度 {now['humidity']}%"]
        for day in result["future"]:
            lines.append(f"{day['date']}   {day['weather']}   {day['temperature']}")
        return {"summary": "\n".join(lines)}
    except (requests.RequestException, ValueError, TypeError, KeyError):
        raise HTTPException(502, "天气查询失败") from None
