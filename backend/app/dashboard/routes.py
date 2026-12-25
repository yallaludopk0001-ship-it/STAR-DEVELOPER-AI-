"""STAR DEVELOPER AI - Dashboard Routes"""

from flask import Flask, render_template, request, jsonify, send_file
from flask_login import LoginManager, login_user, login_required, logout_user, current_user
from ...auth.jwt_auth import verify_token, create_access_token
from ...project_manager.manager import ProjectManager
from ...billing.tracker import UsageTracker
from ...administration.manager import AdministrationManager

# Initialize Flask app
dashboard_app = Flask(__name__)
dashboard_app.secret_key = "__star_developer_ai_secret_key__"

# Initialize extensions
login_manager = LoginManager()
login_manager.init_app(dashboard_app)
login_manager.login_view = "login"

# Initialize managers
project_manager = ProjectManager()
usage_tracker = UsageTracker()
admin_manager = AdministrationManager()

# User loader for Flask-Login
from ...database.models import User  # Assuming User model exists

@login_manager.user_loader
def load_user(user_id):
    # In full implementation, would query User from DB
    return None


# Routes

@dashboard_app.route("/")
@login_required
def index():
    """Main dashboard page."""
    # Get system statistics
    projects = project_manager.list_projects()
    usage_summary = usage_tracker.get_usage_summary(days=30)
    system_health = admin_manager.get_system_health()
    
    return render_template(
        "dashboard/index.html",
        projects=projects,
        usage_summary=usage_summary,
        system_health=system_health,
    )


@dashboard_app.route("/api/projects")
@login_required
def api_projects():
    """API endpoint to list projects."""
    projects = project_manager.list_projects()
    return jsonify({"projects": projects})


@dashboard_app.route("/api/usage")
@login_required
def api_usage():
    """API endpoint to get usage summary."""
    days = request.args.get("days", 30, type=int)
    summary = usage_tracker.get_usage_summary(days=days)
    return jsonify(summary)


@dashboard_app.route("/api/system-health")
@login_required
def api_system_health():
    """API endpoint to get system health."""
    health = admin_manager.get_system_health()
    return jsonify(health)


@dashboard_app.route("/login", methods=["GET", "POST"])
def login():
    """Login page."""
    if request.method == "POST":
        # In full implementation, would authenticate user
        # For now, create a temporary session
        user_id = request.form.get("user_id", "guest")
        token = create_access_token({"sub": user_id})
        login_user_type = type("User", (), {"is_authenticated": True})()
        login_user(login_user_type)
        return jsonify({"token": token, "success": True})
    
    return render_template("auth/login.html")


@dashboard_app.route("/logout")
@login_required
def logout():
    """Logout endpoint."""
    logout_user()
    return jsonify({"success": True})


@dashboard_app.route("/api/create-project", methods=["POST"])
@login_required
def api_create_project():
    """API endpoint to create a project."""
    data = request.json
    name = data.get("name", "")
    description = data.get("description", "")
    technology = data.get("technology", "python")
    
    result = project_manager.create_project(
        name=name,
        description=description,
        technology=technology,
    )
    
    if result:
        return jsonify({"success": True, "project_name": result})
    else:
        return jsonify({"success": False, "error": "Project name already exists"})


@dashboard_app.route("/api/save-file", methods=["POST"])
@login_required
def api_save_file():
    """API endpoint to save a file."""
    data = request.json
    project_name = data.get("project_name", "")
    file_path = data.get("file_path", "")
    content = data.get("content", "")
    
    result = project_manager.save_file(
        project_name=project_name,
        file_path=file_path,
        content=content,
    )
    
    if result:
        return jsonify({"success": True})
    else:
        return jsonify({"success": False, "error": "Failed to save file"})


@dashboard_app.route("/api/delete-file", methods=["POST"])
@login_required
def api_delete_file():
    """API endpoint to delete a file."""
    data = request.json
    project_name = data.get("project_name", "")
    file_path = data.get("file_path", "")
    
    result = project_manager.delete_file(
        project_name=project_name,
        file_path=file_path,
    )
    
    if result:
        return jsonify({"success": True})
    else:
        return jsonify({"success": False, "error": "Failed to delete file"})


@dashboard_app.route("/api/switch-provider", methods=["POST"])
@login_required
def api_switch_provider():
    """API endpoint to switch AI provider."""
    data = request.json
    provider = data.get("provider", "")
    model = data.get("model", "")
    
    from ...router.router import AIRouter
    router = AIRouter()
    
    # Select the model
    selection = router.select_model("coding", preferred_provider=provider)
    
    if selection:
        sel_provider, sel_model = selection
        return jsonify({
            "success": True,
            "provider": sel_provider,
            "model": sel_model,
        })
    else:
        return jsonify({"success": False, "error": "No suitable provider/model found"})


@dashboard_app.route("/api/generate-code", methods=["POST"])
@login_required
def api_generate_code():
    """API endpoint to generate code."""
    data = request.json
    description = data.get("description", "")
    language = data.get("language", "python")
    
    from ...coding_engine.engine import CodingEngine
    from ...router.router import AIRouter
    
    coding_engine = CodingEngine(router=AIRouter())
    
    code = coding_engine.generate_source_code(
        description=description,
        language=language,
    )
    
    return jsonify({
        "success": True,
        "code": code,
    })


@dashboard_app.route("/api/run-tests", methods=["POST"])
@login_required
def api_run_tests():
    """API endpoint to run tests."""
    data = request.json
    project_path = data.get("project_path", "")
    language = data.get("language", "python")
    
    from ...testing_engine.engine import TestingEngine
    
    testing_engine = TestingEngine()
    
    results = testing_engine.run_unit_tests(
        project_path=project_path,
        language=language,
    )
    
    return jsonify(results)