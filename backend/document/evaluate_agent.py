"""Run against a local gateway with a test member. Never submits a cart confirmation."""
import json
import os
import sys
import time
from urllib.request import Request, urlopen


def chat(message):
    body = json.dumps({"message": message, "history": []}).encode()
    request = Request("http://127.0.0.1:8201/mall-portal/shopping-agent/chat", data=body,
                      headers={"Authorization": "Bearer " + os.environ["MALL_EVAL_TOKEN"],
                               "Content-Type": "application/json"})
    with urlopen(request, timeout=90) as response:
        result = json.load(response)
    if result["code"] != 200:
        raise ValueError("chat failed")
    return result["data"]


def main():
    sku = int(os.environ["MALL_EVAL_SKU"])
    cases = [
        ("budget", "搜索10000元以内的手机", "searchProducts", False),
        ("quote", f"只试算 SKU {sku} 的一件商品到手价，不要加入购物车", "quoteSku", False),
        ("cart", f"请将 SKU {sku} 加入购物车，数量1件，生成确认卡片", "quoteSku", True),
    ]
    if "--extended" in sys.argv:
        cases.extend([
            ("guide", "导购加购确认卡片多久有效？请查阅并引用购物指南。", "searchKnowledge", False),
            ("catalog", "请查询商品 37 的详情、规格库存与商品活动券。", "checkStock", False),
            ("bundle", "请组合推荐一台手机和一台电视，合计不超过10000元。", "planBundle", False),
        ])
    passed = 0
    for name, message, expected, needs_card in cases:
        start = time.monotonic()
        try:
            reply = chat(message)
            steps = reply["steps"]
            tools = [step["tool"] for step in steps]
            cards = reply.get("proposals", [])
            ok = expected in tools and len(tools) <= 8 and all(step["success"] for step in steps)
            ok = ok and bool(reply["answer"].strip()) and len(cards) == int(needs_card)
            if needs_card and cards:
                quote = cards[0]["quote"]
                ok = ok and int(quote["skuId"]) == sku and quote["quantity"] == 1
            if name == "budget":
                ok = ok and bool(reply["products"]) and all(float(p["price"]) <= 10000 for p in reply["products"])
            if name == "guide":
                ok = ok and "购物指南.md#1" in reply["answer"] and "5分钟" in reply["answer"].replace(" ", "")
            if name == "catalog":
                ok = ok and {"getProduct", "findProductCoupons"}.issubset(tools)
            if name == "bundle":
                items = reply["products"]
                ok = ok and len({p["id"] for p in items}) == 2 and sum(float(p["price"]) for p in items) <= 10000
                ok = ok and all(any(term in p["name"] for p in items) for term in ("手机", "电视"))
            print(name, reply["traceId"], tools, round(time.monotonic() - start, 2), "s", "PASS" if ok else "FAIL")
            passed += int(ok)
        except Exception as error:
            print(name, "FAIL", type(error).__name__)
    print(f"Passed {passed}/{len(cases)}")
    return int(passed != len(cases))


if __name__ == "__main__":
    sys.exit(main())
