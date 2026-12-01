#!/bin/sh
# Lance l'application dans le conteneur.
# Sur Heroku, la base est donnée par DATABASE_URL (postgres://utilisateur:motdepasse@hote:port/base),
# alors que Spring attend une URL JDBC et les identifiants à part : on la découpe ici à chaque démarrage,
# pour suivre Heroku même quand il change le mot de passe de la base. En local, DATABASE_URL n'existe pas.
if [ -n "$DATABASE_URL" ]; then
	reste=${DATABASE_URL#*://}
	identifiants=${reste%@*}
	adresse=${reste##*@}
	case $adresse in
		*\?*) separateur='&' ;; # l'URL a déjà des paramètres
		*) separateur='?' ;;
	esac
	export SPRING_DATASOURCE_URL="jdbc:postgresql://${adresse}${separateur}sslmode=require"
	export SPRING_DATASOURCE_USERNAME=${identifiants%%:*}
	export SPRING_DATASOURCE_PASSWORD=${identifiants#*:}
fi
# exec : Java remplace le script et reçoit directement l'arrêt envoyé par Heroku
exec java -jar application.jar
