"""STAR DEVELOPER AI - Dashboard Main Module"""

from .routes import dashboard_app

if __name__ == "__main__":
    import os
    host = os.getenv("DASHBOARD_HOST", "0.0.0.0")
    port = int(os.getenv("DASHBOARD_PORT", "5000"))
    debug = os.getenv("DASHBOARD_DEBUG", "False").lower() == "true"
    
    dashboard_app.run(
        host=host,
        port=port,
        debug=debug,
    )