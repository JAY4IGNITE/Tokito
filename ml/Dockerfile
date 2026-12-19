FROM python:3.11-slim
RUN pip install --no-cache-dir numpy scikit-learn tensorflow-cpu
WORKDIR /ml
COPY . /ml
CMD ["python", "train.py"]
